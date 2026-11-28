use axum::{
    Json,
    body::Body,
    extract::{Path, Query, State, rejection::JsonRejection},
    http::{HeaderMap, StatusCode, header},
    response::Response,
};
use pandar_core::{CameraTouchAction, PrinterCamera};
use pandar_protocol::agent::v1::CameraStreamMode;
use serde::{Deserialize, Serialize};

use crate::{
    AppState,
    camera_sessions::{CameraOpenError, CameraSessionRegistry},
    repositories::UserRole,
    routes::{ApiError, auth},
};

use super::helpers::parse_printer_id;

#[derive(Debug, Deserialize)]
pub(crate) struct CameraStreamQuery {
    #[serde(default)]
    camera_id: Option<String>,
}

#[derive(Debug, Serialize)]
pub(crate) struct PrinterCamerasResponse {
    cameras: Vec<PrinterCamera>,
}

#[derive(Debug, Deserialize)]
#[serde(deny_unknown_fields)]
pub(crate) struct CameraTouchRequest {
    action: CameraTouchAction,
    x: f64,
    y: f64,
}

pub(crate) async fn list_printer_cameras(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path((tenant_id, printer_id)): Path<(String, String)>,
) -> Result<Json<PrinterCamerasResponse>, ApiError> {
    let tenant_id = crate::routes::parse_tenant_id(&tenant_id)?;
    auth::authorize_tenant(&state, &headers, tenant_id, UserRole::Viewer).await?;
    let printer_id = parse_printer_id(&printer_id)?;
    let Some(printer) = state
        .printers()
        .get_for_tenant(tenant_id, printer_id)
        .await?
    else {
        return Err(ApiError::not_found("printer_not_found"));
    };

    Ok(Json(PrinterCamerasResponse {
        cameras: printer.cameras,
    }))
}

pub(crate) async fn printer_camera_stream(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path((tenant_id, printer_id)): Path<(String, String)>,
    Query(query): Query<CameraStreamQuery>,
) -> Result<Response, ApiError> {
    open_printer_camera_stream(
        state,
        headers,
        tenant_id,
        printer_id,
        query.camera_id,
        CameraStreamMode::FragmentedMp4,
        "video/mp4",
    )
    .await
}

pub(crate) async fn printer_camera_mjpeg_stream(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path((tenant_id, printer_id)): Path<(String, String)>,
    Query(query): Query<CameraStreamQuery>,
) -> Result<Response, ApiError> {
    open_printer_camera_stream(
        state,
        headers,
        tenant_id,
        printer_id,
        query.camera_id,
        CameraStreamMode::Mjpeg,
        "multipart/x-mixed-replace; boundary=frame",
    )
    .await
}

pub(crate) async fn printer_camera_touch(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path((tenant_id, printer_id, camera_id)): Path<(String, String, String)>,
    payload: Result<Json<CameraTouchRequest>, JsonRejection>,
) -> Result<StatusCode, ApiError> {
    let tenant_id = crate::routes::parse_tenant_id(&tenant_id)?;
    auth::authorize_tenant(&state, &headers, tenant_id, UserRole::Operator).await?;
    let printer_id = parse_printer_id(&printer_id)?;
    let camera_id = camera_id.trim();
    if camera_id.is_empty() {
        return Err(ApiError::not_found("camera_not_found"));
    }
    let Json(payload) = payload.map_err(|_| ApiError::bad_request("invalid_camera_touch"))?;
    if !payload.x.is_finite()
        || !payload.y.is_finite()
        || !(0.0..=1.0).contains(&payload.x)
        || !(0.0..=1.0).contains(&payload.y)
    {
        return Err(ApiError::bad_request("invalid_camera_touch"));
    }
    let Some(printer) = state
        .printers()
        .get_for_tenant(tenant_id, printer_id)
        .await?
    else {
        return Err(ApiError::not_found("printer_not_found"));
    };
    let Some(camera) = printer.cameras.iter().find(|camera| camera.id == camera_id) else {
        return Err(ApiError::not_found("camera_not_found"));
    };
    if !camera.touch_supported {
        return Err(ApiError::bad_request("camera_touch_unsupported"));
    }
    let Some(command_sender) = state
        .sessions()
        .transient_command_sender(tenant_id, printer.agent_id)
        .await
    else {
        return Err(camera_open_error(CameraOpenError::AgentOffline));
    };
    CameraSessionRegistry::send_touch(
        printer.serial_number,
        camera.id.clone(),
        payload.action,
        payload.x,
        payload.y,
        &command_sender,
    )
    .map_err(camera_open_error)?;

    Ok(StatusCode::NO_CONTENT)
}

async fn open_printer_camera_stream(
    state: AppState,
    headers: HeaderMap,
    tenant_id: String,
    printer_id: String,
    requested_camera_id: Option<String>,
    mode: CameraStreamMode,
    content_type: &'static str,
) -> Result<Response, ApiError> {
    let tenant_id = crate::routes::parse_tenant_id(&tenant_id)?;
    auth::authorize_tenant(&state, &headers, tenant_id, UserRole::Viewer).await?;
    let printer_id = parse_printer_id(&printer_id)?;
    let Some(printer) = state
        .printers()
        .get_for_tenant(tenant_id, printer_id)
        .await?
    else {
        return Err(ApiError::not_found("printer_not_found"));
    };
    let requested_camera_id = requested_camera_id
        .map(|id| id.trim().to_owned())
        .filter(|id| !id.is_empty());
    let camera_id = match requested_camera_id {
        Some(camera_id) => {
            if !printer.cameras.iter().any(|camera| camera.id == camera_id) {
                return Err(ApiError::not_found("camera_not_found"));
            }
            Some(camera_id)
        }
        None => printer.cameras.first().map(|camera| camera.id.clone()),
    };

    let Some(command_sender) = state
        .sessions()
        .transient_command_sender(tenant_id, printer.agent_id)
        .await
    else {
        return Err(camera_open_error(CameraOpenError::AgentOffline));
    };
    let stream = state
        .camera_sessions()
        .open_stream_for_camera(
            tenant_id,
            printer.agent_id,
            printer.serial_number,
            camera_id,
            mode,
            command_sender,
        )
        .await
        .map_err(camera_open_error)?;

    Response::builder()
        .header(header::CONTENT_TYPE, content_type)
        .header(header::CACHE_CONTROL, "no-store")
        .body(Body::from_stream(stream))
        .map_err(|_| ApiError::new(StatusCode::INTERNAL_SERVER_ERROR, "internal_server_error"))
}

fn camera_open_error(error: CameraOpenError) -> ApiError {
    match error {
        CameraOpenError::AgentOffline => {
            ApiError::new(StatusCode::SERVICE_UNAVAILABLE, "camera_unavailable")
        }
        CameraOpenError::ChannelClosed | CameraOpenError::ChannelFull => ApiError::new(
            StatusCode::SERVICE_UNAVAILABLE,
            "camera_channel_unavailable",
        ),
        CameraOpenError::Capacity => {
            ApiError::new(StatusCode::TOO_MANY_REQUESTS, "camera_capacity_exceeded")
        }
    }
}
