pub mod brtc;
pub mod camera;
mod camera_source;
pub mod compatibility;
mod configured_gateway;
mod device_features;
pub mod diagnostics;
pub mod discovery;
pub mod file_transfer;
mod firmware;
pub mod ftps;
pub mod materials;
pub mod moonraker;
pub mod mqtt;
mod noop;
mod operations;
mod print;
pub mod runtime;
mod transfer;
mod types;
mod unavailable_transfer;

use crate::AgentConfig;
use anyhow::bail;
use async_trait::async_trait;
pub use camera_source::CameraSource;
pub use configured_gateway::ConfiguredBambuMachineGateway;
pub use device_features::DeviceFeatureCache;
pub(crate) use device_features::DeviceFeatureLease;
#[cfg(test)]
pub(crate) use device_features::transition_pause as device_feature_transition_pause;
use diagnostics::PrinterDiagnosticResult;
use discovery::{DiscoveredPrinter, PrinterDiscoveryResult};
#[cfg(test)]
pub(crate) use firmware::firmware_event_pause;
pub use firmware::{
    FirmwareCacheSnapshot, FirmwareControlOutcome, FirmwareControlPhase, FirmwareExecuteRequest,
    FirmwareExecutionLease, FirmwareGenerationTransition, FirmwareMachineGateway,
    FirmwareModulesDelivery, FirmwareModulesObservation, FirmwareObservationCache,
    FirmwarePrepareRequest, FirmwarePreparedObservation, FirmwarePublishTransition,
    FirmwareRefreshRequest, FirmwareReportContext, FirmwareReservationState,
    FirmwareStatusObservation, FirmwareVersionObservation, firmware_modules_event,
    firmware_status_event,
};
use moonraker::MoonrakerLinkRequest;
pub(crate) use mqtt::report::FirmwareReportReducer;
pub use noop::NoopMachineGateway;
pub use operations::{PrinterAxis, PrinterOperation};
use pandar_protocol::agent::v1::{AgentEvent, PrintProjectFile};
pub(crate) use print::validate_print_project_file_command;
#[cfg(test)]
pub(crate) use runtime::RuntimeReportContext;
pub use types::{
    BambuPrinterEndpoint, MachineJsonPayload, MachineNozzleTemperature, MachineSnapshot,
    MaterialRefreshResult, PrintProjectDispatchResult, PrinterOperationDispatchResult,
    PrinterOperationMqttSummary, PrinterRefreshResult,
};
pub use unavailable_transfer::UnavailableMachineFileTransfer;

#[async_trait]
pub trait BambuMachineGateway: Send + Sync {
    fn redact_error(&self, message: &str) -> String;
    async fn discover_printers(
        &self,
        timeout_seconds: u32,
    ) -> anyhow::Result<PrinterDiscoveryResult>;
    async fn discover_printer_at_host(
        &self,
        host: &str,
        timeout_seconds: u32,
    ) -> anyhow::Result<Option<DiscoveredPrinter>> {
        discovery::discover_printer_at_host(host, timeout_seconds).await
    }
    async fn diagnose_printer(
        &self,
        serial_number: &str,
    ) -> anyhow::Result<PrinterDiagnosticResult>;
    async fn refresh_printers(&self) -> anyhow::Result<Vec<PrinterRefreshResult>>;
    async fn refresh_printer_materials(
        &self,
        serial_number: &str,
        printer_id: Option<&str>,
    ) -> anyhow::Result<MaterialRefreshResult>;
    async fn validate_printer(&self, serial_number: &str) -> anyhow::Result<()>;
    async fn validate_printer_endpoint_identity(
        &self,
        endpoint: &BambuPrinterEndpoint,
    ) -> anyhow::Result<()> {
        bail!(
            "printer endpoint identity validation is not supported for {}",
            endpoint.serial
        )
    }
    async fn print_project_file(
        &self,
        serial_number: &str,
        command: &PrintProjectFile,
        artifact: Vec<u8>,
    ) -> anyhow::Result<PrintProjectDispatchResult>;
    async fn operate_printer(
        &self,
        serial_number: &str,
        _operation: PrinterOperation,
    ) -> anyhow::Result<PrinterOperationDispatchResult> {
        bail!("no Bambu printer configured for serial {serial_number}")
    }
    async fn camera_endpoint(&self, serial_number: &str) -> anyhow::Result<BambuPrinterEndpoint> {
        bail!("no Bambu printer configured for serial {serial_number}")
    }
    async fn camera_source(&self, serial_number: &str) -> anyhow::Result<CameraSource> {
        self.camera_endpoint(serial_number)
            .await
            .map(CameraSource::Bambu)
    }
    async fn camera_source_for_camera(
        &self,
        serial_number: &str,
        camera_id: Option<&str>,
    ) -> anyhow::Result<CameraSource> {
        let _ = camera_id;
        self.camera_source(serial_number).await
    }
    async fn send_camera_touch(
        &self,
        serial_number: &str,
        camera_id: &str,
        action: pandar_core::CameraTouchAction,
        x: f64,
        y: f64,
    ) -> anyhow::Result<()> {
        let _ = (camera_id, action, x, y);
        bail!("camera touch is not supported for printer {serial_number}")
    }
    async fn link_printer(
        &self,
        endpoint: BambuPrinterEndpoint,
        config: &AgentConfig,
        sender: &tokio::sync::mpsc::Sender<AgentEvent>,
    ) -> anyhow::Result<MachineSnapshot> {
        let _ = (endpoint, config, sender);
        bail!("runtime printer linking is not supported by this gateway")
    }
    async fn link_moonraker_printer(
        &self,
        request: MoonrakerLinkRequest,
        sender: &tokio::sync::mpsc::Sender<AgentEvent>,
    ) -> anyhow::Result<MachineSnapshot> {
        let _ = (request, sender);
        bail!("Moonraker printer linking is not supported by this gateway")
    }
}

#[cfg(test)]
mod tests;
