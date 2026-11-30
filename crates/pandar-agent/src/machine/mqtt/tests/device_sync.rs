use super::*;
use pandar_protocol::agent::v1::bambu_device_sync::NozzleDiameter;
use serde_json::json;

#[test]
fn mqtt_snapshot_forwards_raw_device_sync_inputs_independent_of_temperatures() {
    let report = interpret_report(
        &endpoint(),
        json!({"print": {
            "command": "push_status",
            "msg": 0,
            "gcode_state": "IDLE",
            "bed_temper": 26,
            "printer_type": "  N10-ALT  ",
            "home_flag": 4_294_967_295_u64,
            "nozzle_diameter": "0.420",
            "nozzle_type": "H00-N/A",
            "flag3": -1,
            "device": {"extruder": {"state": 0x8F732, "info": [
                {"id": 1, "hnow": -1, "snow": 0xFFFF, "stat": 0xABCD_ABCD_u64, "info": 8},
                {"id": 0, "hnow": 37, "snow": -1, "stat": -2, "info": 0}
            ]}}
        }}),
    );
    assert!(
        report.diagnostics.is_empty(),
        "signed extruder sentinels must not fail snapshot decode: {:?}",
        report.diagnostics
    );
    let proto = report.snapshot.unwrap().into_proto(false);

    assert!(proto.telemetry_authoritative);
    assert_eq!(proto.state, "IDLE");
    assert_eq!(proto.bed_temperature_celsius, "26");
    assert_eq!(proto.nozzle_temperatures.len(), 1);
    assert_eq!(proto.nozzle_temperatures[0].label, "L");
    assert_eq!(proto.nozzle_temperatures[0].snow, Some(0xFFFF));
    assert_eq!(proto.nozzle_temperatures[0].hnow, None);
    let sync = proto.bambu_device_sync.unwrap();
    assert_eq!(sync.printer_type.as_deref(), Some("  N10-ALT  "));
    assert_eq!(sync.home_flag, Some(4_294_967_295));
    assert_eq!(
        sync.nozzle_diameter,
        Some(NozzleDiameter::Text("0.420".to_owned()))
    );
    assert_eq!(sync.nozzle_type.as_deref(), Some("H00-N/A"));
    assert_eq!(sync.flag3, Some(-1));
    let extruder = sync.extruder.unwrap();
    assert_eq!(extruder.state, Some(0x8F732));
    let entries = extruder.info.unwrap().entries;
    assert_eq!(
        entries
            .iter()
            .map(|entry| (entry.id, entry.hnow, entry.snow, entry.stat, entry.info))
            .collect::<Vec<_>>(),
        vec![
            (Some(1), Some(-1), Some(0xFFFF), Some(0xABCD_ABCD), Some(8)),
            (Some(0), Some(37), Some(-1), Some(-2), Some(0)),
        ]
    );

    let no_temp_proto = snapshot_from_json(json!({"print": {
        "device": {"extruder": {"state": -1, "info": [{"id": -1, "hnow": -1, "snow": -1}]}}
    }}))
    .into_proto(false);
    assert!(no_temp_proto.nozzle_temperatures.is_empty());

    let partial = snapshot_from_json(json!({"print": {"nozzle_diameter": 0}}))
        .into_proto(false)
        .bambu_device_sync
        .unwrap();
    assert_eq!(
        partial.nozzle_diameter,
        Some(NozzleDiameter::Number("0".to_owned()))
    );
    assert!(partial.extruder.is_none());
}

#[test]
fn mqtt_switch_only_report_emits_material_patch_and_absent_blocks_are_omitted() {
    let report = interpret_report(
        &endpoint(),
        json!({"print": {"device": {
            "fila_switch": {"in": [-1, 2], "out": [14, 15], "stat": -2, "info": 4_294_967_295_u64}
        }}}),
    );
    assert!(
        report
            .snapshot
            .unwrap()
            .into_proto(false)
            .bambu_device_sync
            .is_none()
    );
    let materials: serde_json::Value =
        serde_json::from_str(report.materials.unwrap().as_json()).unwrap();
    assert_eq!(
        materials["filament_switch"],
        json!({"in": [-1, 2], "out": [14, 15], "stat": -2, "info": 4_294_967_295_u64})
    );
    assert!(materials.get("filament_switch_installed").is_none());
    let absent = interpret_report(&endpoint(), json!({"print": {"device": {}}}));
    assert!(absent.materials.is_none());
    assert!(
        absent
            .snapshot
            .unwrap()
            .into_proto(false)
            .bambu_device_sync
            .is_none()
    );
}
