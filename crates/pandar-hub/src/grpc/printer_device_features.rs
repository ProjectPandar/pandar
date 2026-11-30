use pandar_core::{AgentId, BambuDeviceFeatures, TenantId};
use tonic::Status;

use crate::{
    AppState,
    grpc::commands::repository_status,
    printer_events::{PrinterEvent, project_live_printer},
    sessions::SessionToken,
};
use pandar_protocol::agent::v1::PrinterDeviceFeaturesSnapshot;

pub(super) async fn handle_device_features_snapshot(
    state: &AppState,
    tenant_id: TenantId,
    agent_id: AgentId,
    token: SessionToken,
    snapshot: PrinterDeviceFeaturesSnapshot,
) -> Result<(), Status> {
    let serial = snapshot.serial.trim();
    if serial.is_empty() {
        return Err(Status::invalid_argument("serial must not be blank"));
    }
    let serial = serial.to_owned();
    let features = snapshot
        .device_features
        .and_then(|features| features.bambu_fun_bits)
        .map(BambuDeviceFeatures::from_bits);

    let _lease = state
        .sessions()
        .transition_lease_for_session(agent_id, token)
        .await;
    if !state.sessions().is_current(agent_id, token).await {
        return Ok(());
    }
    let outcome = state
        .printers()
        .update_device_features_if_current(
            tenant_id,
            agent_id,
            &token.persisted_id(),
            &serial,
            features,
        )
        .await
        .map_err(repository_status)?;
    drop(_lease);
    if outcome == crate::repositories::DeviceFeatureUpdateOutcome::Updated {
        let Some(printer) = state
            .printers()
            .get_by_serial_for_tenant(tenant_id, &serial)
            .await
            .map_err(repository_status)?
        else {
            return Ok(());
        };
        let printer_id = printer.id;
        let Some(printer) = state
            .printers()
            .get_with_live_status_for_tenant(tenant_id, &printer_id)
            .await
            .map_err(repository_status)?
        else {
            return Ok(());
        };
        let serial_number = printer.printer.serial_number.clone();
        let materials = state
            .materials()
            .latest_for_printer(tenant_id, &printer_id)
            .await
            .map_err(repository_status)?;
        state
            .publish_printer_event(
                tenant_id,
                PrinterEvent::PrinterSnapshot {
                    printer: Box::new(
                        project_live_printer(state.sessions(), printer, materials).await,
                    ),
                },
            )
            .await;
        state
            .publish_printer_projection_change(tenant_id, &printer_id, &serial_number)
            .await;
    }

    Ok(())
}
