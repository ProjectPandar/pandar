//! Shared Pandar agent↔hub protocol: the tonic-prost generated wire types and
//! the domain conversions both sides use, so adding a wire field changes one
//! crate instead of mirrored copies in the hub and the agent.

mod device_sync;
mod firmware;
mod printers;

pub use device_sync::{core_device_sync, proto_device_sync};
pub use firmware::{core_module, core_upgrade_state, proto_module, proto_upgrade_state};
pub use printers::{
    core_camera_touch_action, core_device_features, proto_camera, proto_camera_touch_action,
    proto_cooling_system, proto_device_features, proto_nozzle_system,
};

pub mod agent {
    pub mod v1 {
        tonic::include_proto!("pandar.agent.v1");
    }
}

#[cfg(test)]
mod tests;
