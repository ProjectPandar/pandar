use std::sync::{
    Arc,
    atomic::{AtomicBool, AtomicUsize, Ordering},
};
use std::time::{Duration, Instant};

use pandar_core::{AgentId, TenantId};
use sea_orm::{ColumnTrait, EntityTrait, PaginatorTrait, QueryFilter};
use serde::Serialize;

use super::*;
use crate::entities::machine_events;

#[derive(Serialize)]
struct OfflineDeviceDeleteArtifact {
    seeded_target_machine_events: u64,
    seeded_survivor_machine_events: u64,
    delete_duration_ms: u128,
    delete_status: u16,
    remaining_target_machine_events: u64,
    remaining_survivor_machine_events: u64,
    concurrent_writes_succeeded: usize,
    concurrent_writes_failed: usize,
}

async fn seed_machine_events(
    database: &crate::db::Database,
    tenant_id: TenantId,
    agent_id: AgentId,
    printer_id: &str,
    key_prefix: &str,
    count: usize,
    created_at: &str,
) {
    let crate::db::Database::Sqlite(pool) = database else {
        panic!("expected SQLite database");
    };
    let mut tx = pool.begin().await.unwrap();
    for index in 0..count {
        sqlx::query(
            "INSERT INTO machine_events (
                id, tenant_id, agent_id, printer_id, job_id, event_key, kind, severity,
                message, code, payload_json, observed_at, created_at
            ) VALUES (?1, ?2, ?3, ?4, NULL, ?5, 'hms', 'warning', '', '10008', '{}', ?6, ?7)",
        )
        .bind(uuid::Uuid::new_v4().to_string())
        .bind(tenant_id.to_string())
        .bind(agent_id.to_string())
        .bind(printer_id)
        .bind(format!("{key_prefix}:{printer_id}:{index}"))
        .bind(created_at)
        .bind(created_at)
        .execute(&mut *tx)
        .await
        .unwrap();
    }
    tx.commit().await.unwrap();
}

async fn printer_machine_event_count(database: &crate::db::Database, printer_id: &str) -> u64 {
    machine_events::Entity::find()
        .filter(machine_events::Column::PrinterId.eq(printer_id))
        .count(&database.sea_orm_connection())
        .await
        .unwrap()
}

#[tokio::test]
async fn delete_offline_printer_with_large_machine_events_succeeds_without_locking_concurrent_writers()
 {
    let state = AppState::file_sqlite_for_tests()
        .await
        .unwrap()
        .with_bootstrap_token(TEST_BOOTSTRAP_TOKEN);
    let app = router(state.clone());
    let (tenant, agent, token) = tenant_and_agent(&state, app.clone()).await;
    let tenant_id = TenantId::parse(&decode::<TenantResponse>(tenant).id).unwrap();
    let agent_id = AgentId::parse(&decode::<AgentResponse>(agent).id).unwrap();
    let target_printer_id = insert_printer_fixture(state.database(), tenant_id, agent_id)
        .await
        .unwrap();
    let survivor_printer_id = insert_printer_fixture(state.database(), tenant_id, agent_id)
        .await
        .unwrap();

    const TARGET_EVENTS: usize = 12_000;
    const SURVIVOR_EVENTS: usize = 50;
    seed_machine_events(
        state.database(),
        tenant_id,
        agent_id,
        &target_printer_id,
        "target",
        TARGET_EVENTS,
        "2026-11-28T00:00:00Z",
    )
    .await;
    seed_machine_events(
        state.database(),
        tenant_id,
        agent_id,
        &survivor_printer_id,
        "survivor",
        SURVIVOR_EVENTS,
        "2026-11-28T00:00:00Z",
    )
    .await;

    let stop = Arc::new(AtomicBool::new(false));
    let succeeded = Arc::new(AtomicUsize::new(0));
    let failed = Arc::new(AtomicUsize::new(0));
    let first_error = Arc::new(std::sync::Mutex::new(None::<(StatusCode, Value)>));
    let writer = {
        let app = app.clone();
        let token = token.clone();
        let survivor_printer_id = survivor_printer_id.clone();
        let stop = Arc::clone(&stop);
        let succeeded = Arc::clone(&succeeded);
        let failed = Arc::clone(&failed);
        let first_error = Arc::clone(&first_error);
        tokio::spawn(async move {
            let mut iteration = 0usize;
            while !stop.load(Ordering::Relaxed) || iteration == 0 {
                iteration += 1;
                let (status, body) = request_as(
                    app.clone(),
                    Method::PATCH,
                    &format!("/api/v1/tenants/{tenant_id}/printers/{survivor_printer_id}"),
                    update_printer_body(
                        "192.168.1.55",
                        "12345678",
                        &format!("Survivor {iteration}"),
                    ),
                    &token,
                )
                .await;
                if status == StatusCode::OK {
                    succeeded.fetch_add(1, Ordering::Relaxed);
                } else {
                    failed.fetch_add(1, Ordering::Relaxed);
                    let mut guard = first_error.lock().unwrap();
                    if guard.is_none() {
                        *guard = Some((status, body));
                    }
                }
            }
        })
    };

    let started = Instant::now();
    let (status, body) = request_as(
        app.clone(),
        Method::DELETE,
        &format!("/api/v1/tenants/{tenant_id}/printers/{target_printer_id}"),
        None,
        &token,
    )
    .await;
    let delete_duration_ms = started.elapsed().as_millis();
    stop.store(true, Ordering::Relaxed);
    writer.await.unwrap();

    assert_eq!(status, StatusCode::OK);
    assert_eq!(decode::<PrinterResponse>(body).id, target_printer_id);

    let remaining_target = printer_machine_event_count(state.database(), &target_printer_id).await;
    let remaining_survivor =
        printer_machine_event_count(state.database(), &survivor_printer_id).await;
    let concurrent_writes_succeeded = succeeded.load(Ordering::Relaxed);
    let concurrent_writes_failed = failed.load(Ordering::Relaxed);

    assert_eq!(remaining_target, 0);
    assert_eq!(remaining_survivor, SURVIVOR_EVENTS as u64);
    assert_eq!(
        concurrent_writes_failed,
        0,
        "concurrent writers must not fail during printer delete: {:?}",
        first_error.lock().unwrap()
    );
    assert!(concurrent_writes_succeeded > 0);

    let (list_status, list_body) = request_as(
        app,
        Method::GET,
        &format!("/api/v1/tenants/{tenant_id}/printers"),
        None,
        &token,
    )
    .await;
    assert_eq!(list_status, StatusCode::OK);
    let printers = decode::<PrinterListResponse>(list_body).printers;
    assert_eq!(printers.len(), 1);
    assert_eq!(printers[0].id, survivor_printer_id);

    let artifact_path = std::path::Path::new(env!("CARGO_MANIFEST_DIR"))
        .join("../../target/e2e-artifacts/offline-device-delete.json");
    if let Some(parent) = artifact_path.parent() {
        std::fs::create_dir_all(parent).unwrap();
    }
    let artifact = OfflineDeviceDeleteArtifact {
        seeded_target_machine_events: TARGET_EVENTS as u64,
        seeded_survivor_machine_events: SURVIVOR_EVENTS as u64,
        delete_duration_ms,
        delete_status: status.as_u16(),
        remaining_target_machine_events: remaining_target,
        remaining_survivor_machine_events: remaining_survivor,
        concurrent_writes_succeeded,
        concurrent_writes_failed,
    };
    std::fs::write(
        &artifact_path,
        serde_json::to_string_pretty(&artifact).unwrap(),
    )
    .unwrap();
}

#[tokio::test]
async fn machine_event_retention_loop_purges_expired_events_in_batches() {
    let state = AppState::file_sqlite_for_tests().await.unwrap();
    let tenant = state
        .tenants()
        .create("me-retention", "ME Retention")
        .await
        .unwrap();
    let agent = state
        .agents()
        .create(tenant.id, "me-retention-agent")
        .await
        .unwrap();
    let printer_id = insert_printer_fixture(state.database(), tenant.id, agent.id)
        .await
        .unwrap();

    seed_machine_events(
        state.database(),
        tenant.id,
        agent.id,
        &printer_id,
        "expired",
        25,
        "2020-01-01T00:00:00Z",
    )
    .await;
    seed_machine_events(
        state.database(),
        tenant.id,
        agent.id,
        &printer_id,
        "fresh",
        12,
        &pandar_core::created_at_now(),
    )
    .await;

    let handle =
        crate::runtime::spawn_machine_event_retention_cleanup_with_cap(state.clone(), 7, 5);
    tokio::time::timeout(Duration::from_secs(5), async {
        loop {
            if printer_machine_event_count(state.database(), &printer_id).await == 5 {
                break;
            }
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
    })
    .await
    .expect("background machine event retention cleanup should purge expired and excess rows");
    handle.abort();
}
