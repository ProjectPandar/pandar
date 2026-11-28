use crate::machine::BambuMachineGateway;
use pandar_protocol::agent::v1::CameraTouchInput;

pub(super) async fn handle_camera_touch<G>(gateway: &G, touch: CameraTouchInput)
where
    G: BambuMachineGateway,
{
    let Some(action) = pandar_protocol::core_camera_touch_action(touch.action) else {
        tracing::warn!(
            serial = %touch.serial_number,
            camera_id = %touch.camera_id,
            "ignoring camera touch command with unspecified action"
        );
        return;
    };
    if !touch.x.is_finite()
        || !touch.y.is_finite()
        || !(0.0..=1.0).contains(&touch.x)
        || !(0.0..=1.0).contains(&touch.y)
    {
        tracing::warn!(
            serial = %touch.serial_number,
            camera_id = %touch.camera_id,
            "ignoring camera touch command with out-of-range coordinates"
        );
        return;
    }
    if let Err(err) = gateway
        .send_camera_touch(
            &touch.serial_number,
            &touch.camera_id,
            action,
            touch.x,
            touch.y,
        )
        .await
    {
        let error = gateway.redact_error(&format!("{err:#}"));
        tracing::warn!(
            serial = %touch.serial_number,
            camera_id = %touch.camera_id,
            error = %error,
            "camera touch dispatch failed"
        );
    }
}
