use std::{process::Stdio, time::Duration};

use anyhow::{Context, bail};
use tokio::{
    io::{AsyncReadExt, AsyncWriteExt},
    process::{Child, Command},
    sync::mpsc,
    time::{MissedTickBehavior, interval},
};

mod discovery;
pub(super) mod touch;

use super::MoonrakerCameraSource;
use crate::machine::camera::{
    ffmpeg_executable, mjpeg_part, multipart_frame_part, take_jpeg_frame,
};
#[cfg(test)]
pub(super) use discovery::camera_client;
pub(super) use discovery::{discover_cameras, resolve_camera, resolve_touch_target};
use touch::is_png;

const SNAPSHOT_INTERVAL: Duration = Duration::from_millis(200);
const INTERACTIVE_SNAPSHOT_INTERVAL: Duration = Duration::from_millis(100);

impl MoonrakerCameraSource {
    pub async fn stream_mjpeg(self, sender: mpsc::Sender<Vec<u8>>) -> anyhow::Result<()> {
        match &self.stream_url {
            Some(stream_url) => self.pipe_stream(stream_url, &sender).await,
            None => self.poll_snapshots(&sender).await,
        }
    }

    /// Produces fragmented MP4 with ffmpeg: by reading the camera's own MJPEG
    /// stream when it exposes one, otherwise by re-encoding polled JPEG or PNG snapshots.
    pub async fn stream_fragmented_mp4(self, sender: mpsc::Sender<Vec<u8>>) -> anyhow::Result<()> {
        let Some(stream_url) = &self.stream_url else {
            return self.encode_snapshots(sender).await;
        };
        let url = self.client.resolve_url(stream_url);
        let mut command = Command::new(ffmpeg_executable());
        command.args([
            "-use_wallclock_as_timestamps",
            "1",
            "-f",
            "mjpeg",
            "-i",
            &url,
        ]);
        encode_fragmented_mp4(&mut command);
        forward_ffmpeg(command, sender).await
    }

    /// Re-frames the camera's multipart stream with Pandar's own boundary.
    async fn pipe_stream(
        &self,
        stream_url: &str,
        sender: &mpsc::Sender<Vec<u8>>,
    ) -> anyhow::Result<()> {
        let mut response = self
            .client
            .open_stream(stream_url)
            .await
            .context("open Moonraker camera stream")?;
        let mut buffer = Vec::new();
        while let Some(chunk) = response
            .chunk()
            .await
            .context("read Moonraker camera stream")?
        {
            buffer.extend_from_slice(&chunk);
            while let Some(frame) = take_jpeg_frame(&mut buffer) {
                if sender.send(mjpeg_part(&frame)).await.is_err() {
                    return Ok(());
                }
            }
        }
        bail!("Moonraker camera stream closed")
    }

    async fn poll_snapshots(&self, sender: &mpsc::Sender<Vec<u8>>) -> anyhow::Result<()> {
        let mut ticker = frame_ticker(self.frame_interval());
        let mut etag: Option<String> = None;
        loop {
            ticker.tick().await;
            let response = self
                .client
                .get_snapshot(&self.snapshot_url, etag.as_deref())
                .await
                .context("fetch Moonraker camera snapshot")?;
            if let Some(new_etag) = response.etag {
                etag = Some(new_etag);
            }
            if response.not_modified || response.bytes.is_empty() {
                continue;
            }
            let content_type = if is_png(&response.bytes) {
                "image/png"
            } else {
                "image/jpeg"
            };
            if sender
                .send(multipart_frame_part(content_type, &response.bytes))
                .await
                .is_err()
            {
                return Ok(());
            }
        }
    }

    async fn encode_snapshots(self, sender: mpsc::Sender<Vec<u8>>) -> anyhow::Result<()> {
        let first = self
            .client
            .get_snapshot(&self.snapshot_url, None)
            .await
            .context("fetch initial Moonraker camera snapshot")?;
        let input_format = if is_png(&first.bytes) {
            "png_pipe"
        } else {
            "mjpeg"
        };
        let framerate = if self.interactive { "10" } else { "5" };
        let mut command = Command::new(ffmpeg_executable());
        command.args(["-f", input_format, "-framerate", framerate, "-i", "pipe:0"]);
        encode_fragmented_mp4(&mut command);
        command.stdin(Stdio::piped());
        let mut process = spawn_ffmpeg(command)?;
        let mut stdin = process
            .stdin
            .take()
            .context("ffmpeg stdin should be piped")?;
        let interval_duration = self.frame_interval();
        let feed = async move {
            let mut etag = first.etag;
            let mut last_frame = first.bytes;
            stdin
                .write_all(&last_frame)
                .await
                .context("write initial camera snapshot to ffmpeg")?;
            let mut ticker = frame_ticker(interval_duration);
            ticker.tick().await;
            loop {
                ticker.tick().await;
                let response = self
                    .client
                    .get_snapshot(&self.snapshot_url, etag.as_deref())
                    .await
                    .context("fetch Moonraker camera snapshot")?;
                if let Some(new_etag) = response.etag {
                    etag = Some(new_etag);
                }
                if !response.not_modified && !response.bytes.is_empty() {
                    last_frame = response.bytes;
                }
                stdin
                    .write_all(&last_frame)
                    .await
                    .context("write camera snapshot to ffmpeg")?;
            }
        };
        tokio::select! {
            result = feed => result,
            result = forward_ffmpeg_output(process, sender) => result,
        }
    }

    fn frame_interval(&self) -> Duration {
        if self.interactive {
            INTERACTIVE_SNAPSHOT_INTERVAL
        } else {
            SNAPSHOT_INTERVAL
        }
    }
}

async fn forward_ffmpeg(command: Command, sender: mpsc::Sender<Vec<u8>>) -> anyhow::Result<()> {
    let process = spawn_ffmpeg(command)?;
    forward_ffmpeg_output(process, sender).await
}

async fn forward_ffmpeg_output(
    mut process: Child,
    sender: mpsc::Sender<Vec<u8>>,
) -> anyhow::Result<()> {
    let mut stdout = process
        .stdout
        .take()
        .context("ffmpeg stdout should be piped")?;
    let mut chunk = vec![0_u8; 16384];
    loop {
        let read = stdout
            .read(&mut chunk)
            .await
            .context("read ffmpeg camera output")?;
        if read == 0 {
            let status = process
                .wait()
                .await
                .context("wait for ffmpeg camera stream")?;
            bail!("ffmpeg camera stream exited with {status}");
        }
        if sender.send(chunk[..read].to_vec()).await.is_err() {
            return Ok(());
        }
    }
}

fn spawn_ffmpeg(mut command: Command) -> anyhow::Result<Child> {
    command.stdout(Stdio::piped());
    command.stderr(Stdio::null());
    command.kill_on_drop(true);
    command
        .spawn()
        .with_context(|| format!("spawn ffmpeg executable {}", ffmpeg_executable()))
}

fn frame_ticker(period: Duration) -> tokio::time::Interval {
    let mut ticker = interval(period);
    ticker.set_missed_tick_behavior(MissedTickBehavior::Delay);
    ticker
}

fn encode_fragmented_mp4(command: &mut Command) {
    command
        .args(["-an", "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2"])
        .args(["-c:v", "libx264", "-preset", "ultrafast"])
        .args(["-tune", "zerolatency", "-pix_fmt", "yuv420p"])
        .args(["-g", "10", "-keyint_min", "10", "-sc_threshold", "0"])
        .args(["-movflags", "frag_keyframe+empty_moov+default_base_moof"])
        .args(["-f", "mp4", "-"]);
}
