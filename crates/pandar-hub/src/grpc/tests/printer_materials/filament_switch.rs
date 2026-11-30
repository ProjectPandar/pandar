use super::*;
use serde_json::{Value, json};

#[tokio::test]
async fn switch_only_material_snapshots_merge_fields_without_inventing_installation() {
    let state = fixture_state().await;
    let _control_plane = start_control_plane(state.clone()).await;
    let (tenant_id, agent_id, printer_id) = fixture_printer(&state).await;
    let token = current_token(&state, agent_id).await;
    let mut receiver = state.printer_events().subscribe(tenant_id).await;
    let mut projected = Vec::new();
    for (second, patch) in [
        (0, json!({"stat": "10"})),
        (
            1,
            json!({"filament_switch": {"in": [-1, 2], "out": [14, 15], "stat": -2, "info": 4_294_967_295_u64}}),
        ),
        (2, json!({"filament_switch": {"out": [0, 1], "info": -1}})),
        (3, json!({"cfg": "10"})),
    ] {
        let mut patch = patch;
        patch["type"] = json!("printer_material_patch");
        patch["observed_at"] = json!(format!("2026-07-02T00:00:0{second}Z"));
        handle_materials_snapshot(
            &state,
            tenant_id,
            agent_id,
            token,
            PrinterMaterialsSnapshot {
                serial: "serial".to_owned(),
                printer_id: printer_id.clone(),
                printer_materials_json: patch.to_string(),
            },
        )
        .await
        .unwrap();
        let PrinterEvent::PrinterSnapshot { printer } = receiver.recv().await.unwrap() else {
            panic!("expected printer snapshot")
        };
        projected.push(serde_json::to_value(printer.materials).unwrap());
    }

    assert_eq!(projected[0]["filament_switch"], Value::Null);
    assert_eq!(
        projected[1]["filament_switch"],
        json!({"in": [-1, 2], "out": [14, 15], "stat": -2, "info": 4_294_967_295_u64})
    );
    assert_eq!(
        projected[2]["filament_switch"],
        json!({"in": [-1, 2], "out": [0, 1], "stat": -2, "info": -1})
    );
    assert_eq!(
        projected[3]["filament_switch"],
        projected[2]["filament_switch"]
    );
    for materials in projected {
        assert_eq!(materials["filament_switch_installed"], Value::Null);
        assert_eq!(materials["stat"], "10");
    }
}
