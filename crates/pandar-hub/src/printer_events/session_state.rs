use pandar_core::{Printer, compatibility::nozzle_rack_slot_count};
use pandar_protocol::agent::v1::AgentCapability;

use crate::{
    repositories::{MaterialSnapshot, PrinterWithLiveStatus},
    sessions::{CurrentAgentSessionSnapshot, SessionRegistry},
};

use super::{PrinterEventPrinter, printer_event_printer};

pub(crate) fn current_bambu_fun(
    printer: &Printer,
    session: Option<&CurrentAgentSessionSnapshot>,
) -> Option<String> {
    session
        .filter(|session| session.supports(AgentCapability::RequiredDeviceFeatures))
        .filter(|session| {
            printer.bambu_device_features_session_id.as_deref()
                == Some(session.persisted_id().as_str())
        })
        .and(printer.bambu_device_features)
        .map(|features| features.to_hex())
}

pub(crate) async fn project_live_printer(
    sessions: &SessionRegistry,
    mut printer: PrinterWithLiveStatus,
    materials: Option<MaterialSnapshot>,
) -> PrinterEventPrinter {
    let stored = &mut printer.printer;
    let session = sessions
        .current_session_snapshot_for(stored.tenant_id, stored.agent_id)
        .await;
    let bambu_fun = current_bambu_fun(stored, session.as_ref());
    let current_nozzle_system = nozzle_rack_slot_count(stored.model.as_deref()).is_some()
        && session.as_ref().is_some_and(|session| {
            session.supports(AgentCapability::H2cAutoNozzleMapping)
                && stored.bambu_nozzle_system_session_id.as_deref()
                    == Some(session.persisted_id().as_str())
        });
    if !current_nozzle_system {
        stored.bambu_nozzle_system = None;
    }
    printer_event_printer(printer, materials, bambu_fun)
}
