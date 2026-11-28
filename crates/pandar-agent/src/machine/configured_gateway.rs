use std::{collections::HashMap, time::Duration};

use anyhow::bail;
use async_trait::async_trait;
use pandar_protocol::agent::v1::PrintProjectFile;

use super::{
    BambuMachineGateway, BambuPrinterEndpoint, DeviceFeatureCache, DeviceFeatureLease,
    MaterialRefreshResult, PrintProjectDispatchResult, PrinterOperation,
    PrinterOperationDispatchResult, PrinterRefreshResult, diagnostics,
    diagnostics::PrinterDiagnosticResult,
    discovery::{self, PrinterDiscoveryResult},
    file_transfer::MachineFileTransfer,
    mqtt::{self, BambuMqttTransport, refresh_printer, refresh_printer_materials},
    operations::dispatch_printer_operation,
    print::dispatch_print_project_file,
    transfer::BambuMachineFileTransfer,
};

#[derive(Debug)]
pub struct ConfiguredBambuMachineGateway<T, F = BambuMachineFileTransfer> {
    printers: Vec<(BambuPrinterEndpoint, T, F)>,
    printer_revisions: HashMap<String, u64>,
    report_timeout: Duration,
}

impl<T> ConfiguredBambuMachineGateway<T> {
    pub fn new(printers: Vec<(BambuPrinterEndpoint, T)>, report_timeout: Duration) -> Self {
        let printer_revisions = printers
            .iter()
            .map(|(endpoint, _)| (endpoint.serial.clone(), 0))
            .collect();
        Self {
            printers: printers
                .into_iter()
                .map(|(endpoint, mqtt)| {
                    let transfer = BambuMachineFileTransfer::new(endpoint.clone());
                    (endpoint, mqtt, transfer)
                })
                .collect(),
            printer_revisions,
            report_timeout,
        }
    }
}

#[async_trait]
impl<T, F> BambuMachineGateway for ConfiguredBambuMachineGateway<T, F>
where
    T: BambuMqttTransport + Send + Sync,
    F: MachineFileTransfer + Send + Sync,
{
    fn redact_error(&self, message: &str) -> String {
        diagnostics::PrinterEndpointSecrets::from_endpoints(
            self.printers.iter().map(|(endpoint, _, _)| endpoint),
        )
        .redact(message)
    }

    async fn discover_printers(
        &self,
        timeout_seconds: u32,
    ) -> anyhow::Result<PrinterDiscoveryResult> {
        discovery::discover_printers(timeout_seconds).await
    }

    async fn diagnose_printer(
        &self,
        serial_number: &str,
    ) -> anyhow::Result<PrinterDiagnosticResult> {
        Ok(diagnostics::diagnose_printer(&self.printers, self.report_timeout, serial_number).await)
    }

    async fn refresh_printers(&self) -> anyhow::Result<Vec<PrinterRefreshResult>> {
        let mut snapshots = Vec::with_capacity(self.printers.len());
        for (endpoint, transport, _) in &self.printers {
            snapshots.push(refresh_printer(transport, endpoint, self.report_timeout).await?);
        }
        Ok(snapshots)
    }

    async fn refresh_printer_materials(
        &self,
        serial_number: &str,
        printer_id: Option<&str>,
    ) -> anyhow::Result<MaterialRefreshResult> {
        let Some((endpoint, mqtt, _)) = self
            .printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
        else {
            bail!("no configured Bambu printer matches serial {serial_number}");
        };

        refresh_printer_materials(mqtt, endpoint, printer_id, self.report_timeout).await
    }

    async fn validate_printer(&self, serial_number: &str) -> anyhow::Result<()> {
        if self
            .printers
            .iter()
            .any(|(endpoint, _, _)| endpoint.serial == serial_number)
        {
            return Ok(());
        }

        bail!("no configured Bambu printer matches serial {serial_number}")
    }

    async fn print_project_file(
        &self,
        serial_number: &str,
        command: &PrintProjectFile,
        artifact: Vec<u8>,
    ) -> anyhow::Result<PrintProjectDispatchResult> {
        let Some((endpoint, mqtt, transfer)) = self
            .printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
        else {
            bail!("no configured Bambu printer matches serial {serial_number}");
        };

        dispatch_print_project_file(endpoint, transfer, mqtt, command, &artifact).await
    }

    async fn operate_printer(
        &self,
        serial_number: &str,
        operation: PrinterOperation,
    ) -> anyhow::Result<PrinterOperationDispatchResult> {
        let Some((endpoint, mqtt, _)) = self
            .printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
        else {
            bail!("no configured Bambu printer matches serial {serial_number}");
        };

        dispatch_printer_operation(endpoint, mqtt, operation, None).await
    }

    async fn camera_endpoint(&self, serial_number: &str) -> anyhow::Result<BambuPrinterEndpoint> {
        let Some((endpoint, _, _)) = self
            .printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
        else {
            bail!("no configured Bambu printer matches serial {serial_number}");
        };
        Ok(endpoint.clone())
    }
}

impl<T, F> ConfiguredBambuMachineGateway<T, F> {
    pub fn configured_printer_count(&self) -> usize {
        self.printers.len()
    }

    pub fn endpoints(&self) -> Vec<BambuPrinterEndpoint> {
        self.printers
            .iter()
            .map(|(endpoint, _, _)| endpoint.clone())
            .collect()
    }

    pub fn endpoint(&self, serial_number: &str) -> Option<BambuPrinterEndpoint> {
        self.printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
            .map(|(endpoint, _, _)| endpoint.clone())
    }

    pub(crate) fn refresh_target(&self, serial_number: &str) -> Option<(BambuPrinterEndpoint, T)>
    where
        T: Clone,
    {
        self.printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
            .map(|(endpoint, transport, _)| (endpoint.clone(), transport.clone()))
    }

    pub(crate) fn device_feature_probe_targets(&self) -> Vec<(BambuPrinterEndpoint, T, u64)>
    where
        T: Clone,
    {
        self.printers
            .iter()
            .map(|(endpoint, transport, _)| {
                (
                    endpoint.clone(),
                    transport.clone(),
                    self.printer_revisions[&endpoint.serial],
                )
            })
            .collect()
    }

    pub(crate) fn device_feature_probe_is_current(
        &self,
        endpoint: &BambuPrinterEndpoint,
        revision: u64,
    ) -> bool {
        self.endpoint(&endpoint.serial).as_ref() == Some(endpoint)
            && self.printer_revisions.get(&endpoint.serial) == Some(&revision)
    }

    pub(crate) async fn probe_device_features(
        &self,
        serial_number: &str,
        cache: &DeviceFeatureCache,
    ) -> anyhow::Result<pandar_core::BambuDeviceFeatures>
    where
        T: BambuMqttTransport,
    {
        let Some((endpoint, transport, _)) = self
            .printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
        else {
            bail!("no configured Bambu printer matches serial {serial_number}");
        };
        mqtt::probe_device_features(transport, endpoint, self.report_timeout, cache).await
    }

    pub(crate) async fn operate_printer_with_device_feature_lease(
        &self,
        serial_number: &str,
        operation: PrinterOperation,
        lease: Option<DeviceFeatureLease>,
    ) -> anyhow::Result<PrinterOperationDispatchResult>
    where
        T: BambuMqttTransport + Send + Sync,
    {
        let Some((endpoint, mqtt, _)) = self
            .printers
            .iter()
            .find(|(endpoint, _, _)| endpoint.serial == serial_number)
        else {
            bail!("no configured Bambu printer matches serial {serial_number}");
        };

        dispatch_printer_operation(endpoint, mqtt, operation, lease).await
    }

    pub fn replace_printer(&mut self, endpoint: BambuPrinterEndpoint, mqtt: T, transfer: F) {
        let revision = self
            .printer_revisions
            .entry(endpoint.serial.clone())
            .or_default();
        *revision += 1;
        self.printers
            .retain(|(existing, _, _)| existing.serial != endpoint.serial);
        self.printers.push((endpoint, mqtt, transfer));
    }

    pub fn with_file_transfer(
        printers: Vec<(BambuPrinterEndpoint, T, F)>,
        report_timeout: Duration,
    ) -> Self {
        let printer_revisions = printers
            .iter()
            .map(|(endpoint, _, _)| (endpoint.serial.clone(), 0))
            .collect();
        Self {
            printers,
            printer_revisions,
            report_timeout,
        }
    }
}
