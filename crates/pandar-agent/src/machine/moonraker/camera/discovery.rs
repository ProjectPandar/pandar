use std::time::Duration;

use anyhow::{Context, bail};
use pandar_core::PrinterCamera;
use tokio::time::timeout;

use super::super::{
    MoonrakerCameraSource, MoonrakerClient, client::Webcam, http_error::MoonrakerHttpError,
};
use super::touch::{TouchTarget, image_dimensions, probe_iframe_touch};

const STREAM_PROBE_TIMEOUT: Duration = Duration::from_secs(5);

pub(in crate::machine::moonraker) async fn discover_cameras(
    client: &MoonrakerClient,
) -> anyhow::Result<Vec<PrinterCamera>> {
    let webcams = enabled_webcams(client).await?;
    let fallback = client.default_port_client();
    let mut cameras = Vec::with_capacity(webcams.len());
    for (id, webcam) in webcams {
        let name = webcam_display_name(&webcam, &id);
        let aspect_ratio = non_blank(&webcam.aspect_ratio);
        let touch_supported = webcam.service.eq_ignore_ascii_case("iframe")
            && probe_iframe_touch(client, fallback.clone(), &webcam.stream_url)
                .await
                .is_some();
        cameras.push(PrinterCamera {
            id,
            name,
            aspect_ratio,
            touch_supported,
        });
    }
    Ok(cameras)
}

pub(in crate::machine::moonraker) async fn resolve_camera(
    client: &MoonrakerClient,
    camera_id: Option<&str>,
) -> anyhow::Result<MoonrakerCameraSource> {
    let webcams = enabled_webcams(client).await?;
    let webcam = match camera_id.map(str::trim).filter(|id| !id.is_empty()) {
        Some(requested_id) => webcams
            .into_iter()
            .find(|(id, _)| id == requested_id)
            .map(|(_, webcam)| webcam)
            .with_context(|| format!("Moonraker camera {requested_id} is not configured"))?,
        None => webcams
            .into_iter()
            .next()
            .map(|(_, webcam)| webcam)
            .context("no enabled Moonraker webcam with a snapshot URL is configured")?,
    };
    let snapshot_url = webcam.snapshot_url.trim().to_owned();
    let is_iframe = webcam.service.eq_ignore_ascii_case("iframe");
    let client = camera_client(client, client.default_port_client(), &snapshot_url).await?;
    let stream_url = if is_iframe {
        None
    } else {
        mjpeg_stream_url(&client, &snapshot_url, webcam.stream_url.trim()).await
    };
    Ok(MoonrakerCameraSource {
        client,
        snapshot_url,
        stream_url,
        interactive: is_iframe,
    })
}

pub(in crate::machine::moonraker) async fn resolve_touch_target(
    client: &MoonrakerClient,
    camera_id: &str,
) -> anyhow::Result<TouchTarget> {
    let requested_id = camera_id.trim();
    let webcam = enabled_webcams(client)
        .await?
        .into_iter()
        .find(|(id, _)| id == requested_id)
        .map(|(_, webcam)| webcam)
        .with_context(|| format!("Moonraker camera {requested_id} is not configured"))?;
    if !webcam.service.eq_ignore_ascii_case("iframe") {
        bail!("Moonraker camera {requested_id} does not support touch input");
    }
    let fallback = client.default_port_client();
    let (touch_client, touch_url) =
        probe_iframe_touch(client, fallback.clone(), &webcam.stream_url)
            .await
            .with_context(|| {
                format!("Moonraker camera {requested_id} does not expose touch input")
            })?;
    let snapshot_url = webcam.snapshot_url.trim();
    let snapshot_bytes = match touch_client.get_bytes(snapshot_url).await {
        Ok(bytes) => bytes,
        Err(_) => {
            camera_client(client, fallback, snapshot_url)
                .await?
                .get_bytes(snapshot_url)
                .await?
        }
    };
    let (width, height) =
        image_dimensions(&snapshot_bytes, non_blank(&webcam.aspect_ratio).as_deref())
            .with_context(|| {
                format!("determine touch screen dimensions for camera {requested_id}")
            })?;
    Ok(TouchTarget {
        client: touch_client,
        touch_url,
        width,
        height,
    })
}

async fn enabled_webcams(client: &MoonrakerClient) -> anyhow::Result<Vec<(String, Webcam)>> {
    let webcams = client
        .webcams()
        .await
        .context("list Moonraker webcams")?
        .into_iter()
        .filter(|webcam| webcam.enabled && !webcam.snapshot_url.trim().is_empty())
        .collect::<Vec<_>>();
    let mut resolved: Vec<(String, Webcam)> = Vec::with_capacity(webcams.len());
    for (index, webcam) in webcams.into_iter().enumerate() {
        let base_id = non_blank(&webcam.uid)
            .or_else(|| non_blank(&webcam.name))
            .unwrap_or_else(|| format!("webcam-{}", index + 1));
        let mut id = base_id.clone();
        let mut suffix = 2;
        while resolved.iter().any(|(existing, _)| existing == &id) {
            id = format!("{base_id}-{suffix}");
            suffix += 1;
        }
        resolved.push((id, webcam));
    }
    Ok(resolved)
}

fn webcam_display_name(webcam: &Webcam, fallback_id: &str) -> String {
    non_blank(&webcam.name).unwrap_or_else(|| fallback_id.to_owned())
}

fn non_blank(value: &str) -> Option<String> {
    let value = value.trim();
    (!value.is_empty()).then(|| value.to_owned())
}

/// The webcam's multipart MJPEG stream, or `None` when only snapshots exist.
async fn mjpeg_stream_url(
    client: &MoonrakerClient,
    snapshot_url: &str,
    advertised: &str,
) -> Option<String> {
    let mut candidates = Vec::new();
    if !advertised.is_empty() {
        candidates.push(advertised.to_owned());
    }
    if let Some((directory, _)) = snapshot_url.rsplit_once('/') {
        candidates.push(format!("{directory}/stream.mjpg"));
        candidates.push(format!("{directory}/stream"));
        candidates.push(format!("{directory}/?action=stream"));
    }
    for candidate in candidates {
        if serves_multipart(client, &candidate).await {
            return Some(candidate);
        }
    }
    None
}

async fn serves_multipart(client: &MoonrakerClient, url: &str) -> bool {
    let response = timeout(STREAM_PROBE_TIMEOUT, client.open_stream(url)).await;
    matches!(
        response,
        Ok(Ok(response)) if response.headers().get(reqwest::header::CONTENT_TYPE)
            .and_then(|value| value.to_str().ok())
            .is_some_and(|content_type| content_type.starts_with("multipart/"))
    )
}

/// Webcams are usually served by the Fluidd/Mainsail nginx on port 80 rather
/// than by Moonraker's own port, so a snapshot the API port does not serve is
/// fetched through `fallback` (the port-80 client) instead.
pub(in crate::machine::moonraker) async fn camera_client(
    client: &MoonrakerClient,
    fallback: Option<MoonrakerClient>,
    snapshot_url: &str,
) -> anyhow::Result<MoonrakerClient> {
    let Some(fallback) = fallback else {
        return Ok(client.clone());
    };
    match client.get_bytes(snapshot_url).await {
        Ok(_) => Ok(client.clone()),
        Err(error) if error.is::<MoonrakerHttpError>() => {
            fallback.get_bytes(snapshot_url).await.with_context(|| {
                format!(
                    "fetch Moonraker camera snapshot from {}",
                    fallback.base_url()
                )
            })?;
            Ok(fallback)
        }
        Err(error) => Err(error),
    }
}
