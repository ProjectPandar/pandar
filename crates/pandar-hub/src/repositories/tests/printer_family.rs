use pandar_core::{PrinterCamera, PrinterFamily};

use super::*;

#[tokio::test]
async fn sqlite_moonraker_printer_family_round_trips() {
    assert_moonraker_family_round_trip(sqlite_database().await).await;
}

#[tokio::test]
async fn postgres_moonraker_printer_family_round_trips_when_configured() {
    let Some(database) = postgres::postgres_database().await else {
        eprintln!("skipping PostgreSQL test; PANDAR_TEST_POSTGRES_URL is not set");
        return;
    };
    assert_moonraker_family_round_trip((*database).clone()).await;
}

/// A keyless Moonraker link persists its family and discovered cameras; later
/// non-authoritative telemetry (which defaults to the Bambu wire value and
/// empty cameras) must not overwrite either.
async fn assert_moonraker_family_round_trip(database: Database) {
    let tenants = TenantRepository::new(database.clone());
    let agents = AgentRepository::new(database.clone());
    let printers = PrinterRepository::new(database);
    let tenant = tenants.create("acme", "Acme Labs").await.unwrap();
    let agent = agents.create(tenant.id, "agent").await.unwrap();
    let expected_cameras = vec![
        PrinterCamera {
            id: "cam-case-uid".to_owned(),
            name: "case".to_owned(),
            aspect_ratio: Some("16:9".to_owned()),
            touch_supported: false,
        },
        PrinterCamera {
            id: "cam-gui-uid".to_owned(),
            name: "gui".to_owned(),
            aspect_ratio: Some("480:320".to_owned()),
            touch_supported: true,
        },
    ];

    let linked = printers
        .upsert_snapshot(
            tenant.id,
            agent.id,
            snapshot(
                PrinterFamily::Moonraker,
                Some("192.0.2.40:7125"),
                true,
                true,
                expected_cameras.clone(),
            ),
        )
        .await
        .unwrap();
    assert_eq!(linked.printer_family, PrinterFamily::Moonraker);
    assert_eq!(linked.host.as_deref(), Some("192.0.2.40:7125"));
    assert_eq!(linked.access_code, None);
    assert_eq!(linked.cameras, expected_cameras);

    printers
        .upsert_snapshot(
            tenant.id,
            agent.id,
            snapshot(PrinterFamily::BambuLab, None, false, false, Vec::new()),
        )
        .await
        .unwrap();
    let stored = printers
        .get_for_tenant(tenant.id, &linked.id)
        .await
        .unwrap()
        .unwrap();
    assert_eq!(stored.printer_family, PrinterFamily::Moonraker);
    assert_eq!(stored.host.as_deref(), Some("192.0.2.40:7125"));
    assert_eq!(stored.cameras, expected_cameras);
}

fn snapshot(
    printer_family: PrinterFamily,
    host: Option<&str>,
    connection_authoritative: bool,
    telemetry_authoritative: bool,
    cameras: Vec<PrinterCamera>,
) -> PrinterSnapshotUpsert {
    PrinterSnapshotUpsert {
        printer_family,
        serial_number: "A1B2C3D4E5F60718".to_owned(),
        host: host.map(str::to_owned),
        access_code: None,
        name: "Workshop U1".to_owned(),
        model: Some("Snapmaker U1".to_owned()),
        status: Some("IDLE".to_owned()),
        observed_at: "2026-11-11T00:00:00Z".to_owned(),
        nozzle_temperatures: Vec::new(),
        active_nozzle: None,
        bed_temperature_celsius: None,
        bed_target_temperature_celsius: None,
        chamber_temperature_celsius: None,
        chamber_target_temperature_celsius: None,
        chamber_light_on: None,
        cooling_system: None,
        cameras,
        nozzle_system: None,
        bambu_device_sync: None,
        connection_authoritative,
        telemetry_authoritative,
    }
}
