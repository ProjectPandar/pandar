use std::time::Duration;

use anyhow::Context;
use tokio::task::JoinHandle;

use crate::{AppState, repositories::machine_events};

const MACHINE_EVENT_RETENTION_CLEANUP_INTERVAL: Duration = Duration::from_secs(3600);

pub fn spawn_machine_event_retention_cleanup(
    state: AppState,
    retention_days: i64,
) -> JoinHandle<()> {
    spawn_machine_event_retention_cleanup_with_cap(
        state,
        retention_days,
        machine_events::MAX_MACHINE_EVENTS_PER_PRINTER,
    )
}

pub(crate) fn spawn_machine_event_retention_cleanup_with_cap(
    state: AppState,
    retention_days: i64,
    max_per_printer: u64,
) -> JoinHandle<()> {
    tokio::spawn(async move {
        let mut ticker = tokio::time::interval(MACHINE_EVENT_RETENTION_CLEANUP_INTERVAL);
        ticker.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);
        loop {
            ticker.tick().await;
            let now = pandar_core::created_at_now();
            match purge_expired_machine_events_once(&state, &now, retention_days, max_per_printer)
                .await
            {
                Ok(0) => {}
                Ok(deleted) => {
                    tracing::info!(
                        deleted,
                        retention_days,
                        max_per_printer,
                        "purged expired or excess machine events"
                    );
                }
                Err(err) => {
                    tracing::error!(
                        error = %crate::redaction::redact_secrets(&format!("{err:#}")),
                        "failed to purge expired or excess machine events"
                    );
                }
            }
        }
    })
}

fn retention_cutoff(now: &str, retention_days: i64) -> anyhow::Result<String> {
    let parsed = time::OffsetDateTime::parse(now, &time::format_description::well_known::Rfc3339)
        .context("failed to parse machine event retention cleanup timestamp")?;
    (parsed - time::Duration::days(retention_days))
        .format(&time::format_description::well_known::Rfc3339)
        .context("failed to format machine event retention cleanup cutoff")
}

async fn purge_expired_machine_events_once(
    state: &AppState,
    now: &str,
    retention_days: i64,
    max_per_printer: u64,
) -> anyhow::Result<u64> {
    let cutoff = retention_cutoff(now, retention_days)?;
    let expired = machine_events::purge_older_than_in_batches(
        state.database(),
        &cutoff,
        machine_events::MACHINE_EVENT_DELETE_BATCH_SIZE,
    )
    .await
    .context("failed to purge expired machine events")?;
    let trimmed = machine_events::trim_per_printer_excess_in_batches(
        state.database(),
        max_per_printer,
        machine_events::MACHINE_EVENT_DELETE_BATCH_SIZE,
    )
    .await
    .context("failed to trim excess per-printer machine events")?;
    Ok(expired + trimmed)
}
