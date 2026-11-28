use std::time::Duration;

use anyhow::Context;
use reqwest::RequestBuilder;

use super::{API_KEY_HEADER, MoonrakerClient, REQUEST_TIMEOUT};
use crate::machine::moonraker::http_error::MoonrakerHttpError;

const TOUCH_TIMEOUT: Duration = Duration::from_secs(3);

#[derive(Debug, Clone)]
pub(in crate::machine::moonraker) struct SnapshotResponse {
    pub(in crate::machine::moonraker) bytes: Vec<u8>,
    pub(in crate::machine::moonraker) etag: Option<String>,
    pub(in crate::machine::moonraker) not_modified: bool,
}

async fn send_resource(builder: RequestBuilder) -> anyhow::Result<reqwest::Response> {
    let response = builder.send().await.map_err(reqwest::Error::without_url)?;
    let status = response.status();
    if !status.is_success() {
        return Err(MoonrakerHttpError {
            what: "camera resource".to_owned(),
            status,
            body: String::new(),
        }
        .into());
    }
    Ok(response)
}

impl MoonrakerClient {
    /// Fetches a raw resource (camera snapshot) relative to the printer host.
    pub(in crate::machine::moonraker) async fn get_bytes(
        &self,
        url: &str,
    ) -> anyhow::Result<Vec<u8>> {
        let response = send_resource(self.get(url).timeout(REQUEST_TIMEOUT))
            .await
            .context("request Moonraker camera snapshot")?;
        Ok(response
            .bytes()
            .await
            .map_err(reqwest::Error::without_url)
            .context("read Moonraker camera snapshot")?
            .to_vec())
    }

    /// Fetches a snapshot with optional `If-None-Match` ETag revalidation.
    pub(in crate::machine::moonraker) async fn get_snapshot(
        &self,
        url: &str,
        if_none_match: Option<&str>,
    ) -> anyhow::Result<SnapshotResponse> {
        let mut builder = self.get(url).timeout(REQUEST_TIMEOUT);
        if let Some(etag) = if_none_match {
            builder = builder.header(reqwest::header::IF_NONE_MATCH, etag);
        }
        let response = builder
            .send()
            .await
            .map_err(reqwest::Error::without_url)
            .context("request Moonraker camera snapshot")?;
        let status = response.status();
        let etag = response
            .headers()
            .get(reqwest::header::ETAG)
            .and_then(|value| value.to_str().ok())
            .map(str::to_owned);
        if status == reqwest::StatusCode::NOT_MODIFIED {
            return Ok(SnapshotResponse {
                bytes: Vec::new(),
                etag,
                not_modified: true,
            });
        }
        if !status.is_success() {
            return Err(MoonrakerHttpError {
                what: "camera resource".to_owned(),
                status,
                body: String::new(),
            }
            .into());
        }
        let bytes = response
            .bytes()
            .await
            .map_err(reqwest::Error::without_url)
            .context("read Moonraker camera snapshot")?
            .to_vec();
        Ok(SnapshotResponse {
            bytes,
            etag,
            not_modified: false,
        })
    }

    /// Fetches a short text resource relative to the printer host (e.g. an iframe page).
    pub(in crate::machine::moonraker) async fn get_text(
        &self,
        url: &str,
    ) -> anyhow::Result<String> {
        let response = send_resource(self.get(url).timeout(TOUCH_TIMEOUT))
            .await
            .context("request Moonraker camera page")?;
        response
            .text()
            .await
            .map_err(reqwest::Error::without_url)
            .context("read Moonraker camera page")
    }

    /// Sends an empty POST to a printer-relative resource (e.g. touchscreen input).
    pub(in crate::machine::moonraker) async fn post_empty(&self, url: &str) -> anyhow::Result<()> {
        let builder = self.http.post(self.resolve_url(url)).timeout(TOUCH_TIMEOUT);
        let builder = match &self.api_key {
            Some(key) => builder.header(API_KEY_HEADER, key),
            None => builder,
        };
        send_resource(builder)
            .await
            .context("send Moonraker camera touch event")
            .map(drop)
    }

    /// Opens a long-lived GET on a printer-relative resource such as an MJPEG
    /// webcam stream. Without a total timeout, the response stays open for as
    /// long as the camera session runs.
    pub(in crate::machine::moonraker) async fn open_stream(
        &self,
        url: &str,
    ) -> anyhow::Result<reqwest::Response> {
        send_resource(self.get(url))
            .await
            .context("open Moonraker camera stream")
    }

    fn get(&self, url: &str) -> RequestBuilder {
        let builder = self.http.get(self.resolve_url(url));
        match &self.api_key {
            Some(key) => builder.header(API_KEY_HEADER, key),
            None => builder,
        }
    }
}
