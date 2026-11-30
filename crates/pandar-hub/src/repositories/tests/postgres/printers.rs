use super::*;
use pandar_core::device_sync::{BambuDeviceSync, BambuExtruder};

#[tokio::test]
async fn postgres_printer_repository_upsert_list_when_configured() {
    let Some(database) = postgres_database().await else {
        eprintln!("skipping PostgreSQL test; PANDAR_TEST_POSTGRES_URL is not set");
        return;
    };

    let tenants = TenantRepository::new(database.clone());
    let agents = AgentRepository::new(database.clone());
    let printers = PrinterRepository::new(database.clone());
    let tenant = tenants.create("acme", "Acme Labs").await.unwrap();
    let agent = agents.create(tenant.id, "agent").await.unwrap();

    let created = printers
        .upsert_snapshot(
            tenant.id,
            agent.id,
            PrinterSnapshotUpsert {
                printer_family: pandar_core::PrinterFamily::BambuLab,
                serial_number: "SN-001".to_string(),
                host: Some("192.0.2.10".to_string()),
                access_code: Some("12345678".to_string()),
                name: "Garage A1".to_string(),
                model: Some("A1 Mini".to_string()),
                status: Some("idle".to_string()),
                observed_at: "2026-06-21T00:00:00Z".to_string(),
                nozzle_temperatures: Vec::new(),
                active_nozzle: None,
                bed_temperature_celsius: None,
                bed_target_temperature_celsius: None,
                chamber_temperature_celsius: None,
                chamber_target_temperature_celsius: None,
                chamber_light_on: None,
                cooling_system: None,
                cameras: Vec::new(),
                nozzle_system: None,
                bambu_device_sync: Some(BambuDeviceSync {
                    printer_type: Some("A1-live".to_owned()),
                    extruder: Some(BambuExtruder {
                        state: Some(-1),
                        info: None,
                    }),
                    ..Default::default()
                }),
                connection_authoritative: false,
                telemetry_authoritative: true,
            },
        )
        .await
        .unwrap();
    printers
        .update_details_with_audit(
            tenant.id,
            &created.id,
            "Garage A1".to_owned(),
            "192.0.2.11".to_owned(),
            Some("edited-access-code".to_owned()),
            AuditActor::no_auth(),
        )
        .await
        .unwrap();
    let updated = printers
        .upsert_snapshot(
            tenant.id,
            agent.id,
            PrinterSnapshotUpsert {
                printer_family: pandar_core::PrinterFamily::BambuLab,
                serial_number: "SN-001".to_string(),
                host: Some("192.0.2.10".to_owned()),
                access_code: Some("12345678".to_owned()),
                name: "Ignored Snapshot Name".to_string(),
                model: Some("A1 Mini".to_string()),
                status: Some("printing".to_string()),
                observed_at: "2026-06-21T00:05:00Z".to_string(),
                nozzle_temperatures: Vec::new(),
                active_nozzle: None,
                bed_temperature_celsius: None,
                bed_target_temperature_celsius: None,
                chamber_temperature_celsius: None,
                chamber_target_temperature_celsius: None,
                chamber_light_on: None,
                cooling_system: None,
                cameras: Vec::new(),
                nozzle_system: None,
                bambu_device_sync: Some(BambuDeviceSync {
                    extruder: Some(BambuExtruder {
                        state: None,
                        info: Some(vec![]),
                    }),
                    flag3: Some(0),
                    ..Default::default()
                }),
                connection_authoritative: false,
                telemetry_authoritative: true,
            },
        )
        .await
        .unwrap();

    assert_eq!(updated.id, created.id);
    assert_eq!(updated.created_at, created.created_at);
    assert_eq!(updated.name, "Garage A1");
    assert_eq!(updated.host.as_deref(), Some("192.0.2.11"));
    assert_eq!(updated.access_code.as_deref(), Some("edited-access-code"));
    assert_eq!(updated.status, "printing");
    assert_eq!(updated.last_seen_at, "2026-06-21T00:05:00Z");
    assert_eq!(
        updated.bambu_device_sync,
        Some(BambuDeviceSync {
            printer_type: Some("A1-live".to_owned()),
            extruder: Some(BambuExtruder {
                state: Some(-1),
                info: Some(vec![])
            }),
            flag3: Some(0),
            ..Default::default()
        })
    );
    let Database::Postgres(pool) = &*database else {
        panic!("expected PostgreSQL database");
    };
    let (plaintext, encrypted): (Option<String>, Option<String>) =
        sqlx::query_as("SELECT access_code, access_code_encrypted FROM printers WHERE id = $1")
            .bind(&created.id)
            .fetch_one(pool)
            .await
            .unwrap();
    assert_eq!(plaintext, None);
    assert!(
        encrypted
            .as_deref()
            .is_some_and(|value| value.starts_with("v1:"))
    );

    let authoritative = printers
        .upsert_snapshot(
            tenant.id,
            agent.id,
            PrinterSnapshotUpsert {
                printer_family: pandar_core::PrinterFamily::BambuLab,
                serial_number: "SN-001".to_string(),
                host: Some("192.0.2.12".to_owned()),
                access_code: Some("reloaded-access-code".to_owned()),
                name: "Ignored Snapshot Name".to_string(),
                model: Some("A1 Mini".to_string()),
                status: Some("idle".to_string()),
                observed_at: "2026-06-21T00:10:00Z".to_string(),
                nozzle_temperatures: Vec::new(),
                active_nozzle: None,
                bed_temperature_celsius: Some("60".to_owned()),
                bed_target_temperature_celsius: None,
                chamber_temperature_celsius: None,
                chamber_target_temperature_celsius: None,
                chamber_light_on: None,
                cooling_system: None,
                cameras: Vec::new(),
                nozzle_system: None,
                bambu_device_sync: None,
                connection_authoritative: true,
                telemetry_authoritative: true,
            },
        )
        .await
        .unwrap();
    assert_eq!(authoritative.host.as_deref(), Some("192.0.2.12"));
    assert_eq!(
        authoritative.access_code.as_deref(),
        Some("reloaded-access-code")
    );
    let partial = printers
        .upsert_snapshot(
            tenant.id,
            agent.id,
            PrinterSnapshotUpsert {
                printer_family: pandar_core::PrinterFamily::BambuLab,
                serial_number: "SN-001".to_string(),
                host: None,
                access_code: None,
                name: "Ignored Snapshot Name".to_string(),
                model: None,
                status: None,
                observed_at: "2026-06-21T00:15:00Z".to_string(),
                nozzle_temperatures: Vec::new(),
                active_nozzle: None,
                bed_temperature_celsius: None,
                bed_target_temperature_celsius: None,
                chamber_temperature_celsius: None,
                chamber_target_temperature_celsius: None,
                chamber_light_on: None,
                cooling_system: None,
                cameras: Vec::new(),
                nozzle_system: None,
                bambu_device_sync: None,
                connection_authoritative: false,
                telemetry_authoritative: false,
            },
        )
        .await
        .unwrap();
    assert_eq!(partial.status, "idle");
    assert_eq!(partial.bed_temperature_celsius.as_deref(), Some("60"));
    assert_eq!(
        printers.list_for_tenant(tenant.id).await.unwrap(),
        vec![partial]
    );
}

#[tokio::test]
async fn postgres_delete_printer_and_agent_purge_machine_events_when_configured() {
    let Some(database) = postgres_database().await else {
        eprintln!("skipping PostgreSQL test; PANDAR_TEST_POSTGRES_URL is not set");
        return;
    };

    let tenants = TenantRepository::new(database.clone());
    let agents = AgentRepository::new(database.clone());
    let printers = PrinterRepository::new(database.clone());
    let tenant = tenants
        .create("pg-delete-me", "PG Delete Machine Events")
        .await
        .unwrap();
    let agent = agents.create(tenant.id, "pg-delete-agent").await.unwrap();
    let printer_a =
        crate::repositories::test_helpers::insert_printer_fixture(&database, tenant.id, agent.id)
            .await
            .unwrap();
    let printer_b =
        crate::repositories::test_helpers::insert_printer_fixture(&database, tenant.id, agent.id)
            .await
            .unwrap();

    let Database::Postgres(pool) = &*database else {
        panic!("expected PostgreSQL database");
    };
    for (printer_id, count) in [(&printer_a, 15_usize), (&printer_b, 10_usize)] {
        for index in 0..count {
            sqlx::query(
                "INSERT INTO machine_events (
                    id, tenant_id, agent_id, printer_id, job_id, event_key, kind, severity,
                    message, code, payload_json, observed_at, created_at
                ) VALUES ($1, $2, $3, $4, NULL, $5, 'hms', 'warning', '', '10008', '{}', $6, $6)",
            )
            .bind(uuid::Uuid::new_v4().to_string())
            .bind(tenant.id.to_string())
            .bind(agent.id.to_string())
            .bind(printer_id)
            .bind(format!("pg-delete:{printer_id}:{index}"))
            .bind("2026-11-28T00:00:00Z")
            .execute(pool)
            .await
            .unwrap();
        }
    }

    // Online agent delete must fail with AgentOnline and preserve its printers' machine events.
    agents
        .claim_online_session(
            tenant.id,
            agent.id,
            "pg-online-session",
            "0.2.2",
            "2026-11-28T00:00:00Z",
        )
        .await
        .unwrap();
    assert!(matches!(
        agents
            .delete_offline_with_audit(tenant.id, agent.id, AuditActor::no_auth())
            .await
            .unwrap_err(),
        RepositoryError::AgentOnline
    ));
    let count_while_online: i64 = sqlx::query_scalar("SELECT COUNT(*) FROM machine_events")
        .fetch_one(pool)
        .await
        .unwrap();
    assert_eq!(count_while_online, 25);

    // Per-printer cap trim works on PostgreSQL and keeps only the newest rows per printer.
    let trimmed =
        crate::repositories::machine_events::trim_per_printer_excess_in_batches(&database, 12, 5)
            .await
            .unwrap();
    assert_eq!(trimmed, 3);
    let count_after_trim: i64 = sqlx::query_scalar("SELECT COUNT(*) FROM machine_events")
        .fetch_one(pool)
        .await
        .unwrap();
    assert_eq!(count_after_trim, 22);

    // Deleting printer_a clears its machine events while leaving printer_b's intact.
    printers
        .delete_with_audit(tenant.id, &printer_a, AuditActor::no_auth())
        .await
        .unwrap();
    let count_after_printer_delete: i64 = sqlx::query_scalar("SELECT COUNT(*) FROM machine_events")
        .fetch_one(pool)
        .await
        .unwrap();
    assert_eq!(count_after_printer_delete, 10);

    // Deleting the offline agent clears printer_b and its remaining machine events.
    agents
        .mark_offline_if_current(
            tenant.id,
            agent.id,
            "pg-online-session",
            "2026-11-28T00:01:00Z",
        )
        .await
        .unwrap();
    agents
        .delete_offline_with_audit(tenant.id, agent.id, AuditActor::no_auth())
        .await
        .unwrap();
    let count_after_agent_delete: i64 = sqlx::query_scalar("SELECT COUNT(*) FROM machine_events")
        .fetch_one(pool)
        .await
        .unwrap();
    assert_eq!(count_after_agent_delete, 0);
}
