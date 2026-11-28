use anyhow::Context;
use pandar_core::CameraTouchAction;

use super::super::{MoonrakerClient, http_error::MoonrakerHttpError};

const PNG_SIGNATURE: [u8; 8] = [0x89, b'P', b'N', b'G', 0x0d, 0x0a, 0x1a, 0x0a];

#[derive(Debug, Clone)]
pub(in crate::machine::moonraker) struct TouchTarget {
    pub(super) client: MoonrakerClient,
    pub(super) touch_url: String,
    pub(super) width: u32,
    pub(super) height: u32,
}

/// Probes an iframe webcam page for the `touch?a=` endpoint convention used by
/// screen-apps (e.g. Snapmaker U1 `/screen/`), returning the resolved client and
/// relative touch URL when supported.
pub(super) async fn probe_iframe_touch(
    client: &MoonrakerClient,
    fallback: Option<MoonrakerClient>,
    stream_url: &str,
) -> Option<(MoonrakerClient, String)> {
    let stream_url = stream_url.trim();
    if stream_url.is_empty() {
        return None;
    }
    let (resolved_client, html) = match client.get_text(stream_url).await {
        Ok(html) => (client.clone(), html),
        Err(error) if error.is::<MoonrakerHttpError>() => {
            let fallback = fallback?;
            let html = fallback.get_text(stream_url).await.ok()?;
            (fallback, html)
        }
        Err(_) => return None,
    };
    if html.contains("touch?a=") {
        Some((resolved_client, resolve_touch_url(stream_url)))
    } else {
        None
    }
}

/// Resolves `touch` relative to a webcam's `stream_url` directory.
pub(super) fn resolve_touch_url(stream_url: &str) -> String {
    let path = stream_url.split(['?', '#']).next().unwrap_or(stream_url);
    if path.ends_with('/') {
        format!("{path}touch")
    } else if let Some((dir, _)) = path.rsplit_once('/') {
        format!("{dir}/touch")
    } else {
        "touch".to_owned()
    }
}

pub(super) fn is_png(bytes: &[u8]) -> bool {
    bytes.starts_with(&PNG_SIGNATURE)
}

pub(super) fn image_dimensions(bytes: &[u8], aspect_ratio: Option<&str>) -> Option<(u32, u32)> {
    png_dimensions(bytes)
        .or_else(|| jpeg_dimensions(bytes))
        .or_else(|| aspect_ratio.and_then(parse_aspect_ratio))
}

fn png_dimensions(bytes: &[u8]) -> Option<(u32, u32)> {
    if bytes.len() < 24 || !is_png(bytes) || &bytes[12..16] != b"IHDR" {
        return None;
    }
    let width = u32::from_be_bytes(bytes[16..20].try_into().ok()?);
    let height = u32::from_be_bytes(bytes[20..24].try_into().ok()?);
    (width > 0 && height > 0).then_some((width, height))
}

fn jpeg_dimensions(bytes: &[u8]) -> Option<(u32, u32)> {
    if bytes.len() < 4 || bytes[0] != 0xff || bytes[1] != 0xd8 {
        return None;
    }
    let mut index = 2;
    while index + 1 < bytes.len() {
        while index < bytes.len() && bytes[index] != 0xff {
            index += 1;
        }
        while index < bytes.len() && bytes[index] == 0xff {
            index += 1;
        }
        if index >= bytes.len() {
            break;
        }
        let marker = bytes[index];
        index += 1;
        if matches!(marker, 0xd8 | 0xd9 | 0x01 | 0xd0..=0xd7) {
            continue;
        }
        if index + 2 > bytes.len() {
            break;
        }
        let length = usize::from(u16::from_be_bytes([bytes[index], bytes[index + 1]]));
        if length < 2 || index + length > bytes.len() {
            break;
        }
        if matches!(marker, 0xc0..=0xc2) && length >= 7 {
            let height = u32::from(u16::from_be_bytes([bytes[index + 3], bytes[index + 4]]));
            let width = u32::from(u16::from_be_bytes([bytes[index + 5], bytes[index + 6]]));
            return (width > 0 && height > 0).then_some((width, height));
        }
        index += length;
    }
    None
}

fn parse_aspect_ratio(value: &str) -> Option<(u32, u32)> {
    let (width, height) = value.trim().split_once(':')?;
    let width = width.trim().parse::<u32>().ok()?;
    let height = height.trim().parse::<u32>().ok()?;
    (width >= 64 && height >= 64).then_some((width, height))
}

pub(in crate::machine::moonraker) async fn send_touch_event(
    target: &TouchTarget,
    action: CameraTouchAction,
    x: f64,
    y: f64,
) -> anyhow::Result<()> {
    let max_x = f64::from(target.width.saturating_sub(1));
    let max_y = f64::from(target.height.saturating_sub(1));
    let px = (x.clamp(0.0, 1.0) * f64::from(target.width))
        .round()
        .clamp(0.0, max_x) as u32;
    let py = (y.clamp(0.0, 1.0) * f64::from(target.height))
        .round()
        .clamp(0.0, max_y) as u32;
    let url = format!("{}?a={}&x={px}&y={py}", target.touch_url, action.as_str());
    target
        .client
        .post_empty(&url)
        .await
        .with_context(|| format!("dispatch touch {} at ({px}, {py})", action.as_str()))
}
