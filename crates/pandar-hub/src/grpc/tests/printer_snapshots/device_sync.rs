use super::*;
use pandar_protocol::agent::v1::{
    BambuDeviceSync, BambuExtruder, BambuExtruderEntries, BambuExtruderInfo,
    bambu_device_sync::NozzleDiameter,
};
use serde_json::{Value, json};

#[tokio::test]
async fn device_sync_exposes_fun_only_for_the_current_capable_session() {
    use pandar_protocol::agent::v1::AgentCapability;

    let state = fixture_state().await;
    let _control_plane = start_control_plane(state.clone()).await;
    let (tenant_id, agent_id) = tenant_agent(&state).await;
    let mut hello = hello_event(tenant_id, agent_id);
    let Some(agent_event::Event::Hello(payload)) = &mut hello.event else {
        unreachable!()
    };
    payload.capabilities = vec![AgentCapability::RequiredDeviceFeatures as i32];
    let (_stream, _sender) = connect_live(&state, vec![hello.clone()]).await.unwrap();
    let token = state
        .sessions()
        .current_token(tenant_id, agent_id)
        .await
        .unwrap();
    let mut receiver = state.printer_events().subscribe(tenant_id).await;
    let input = snapshot("SYNC-FUN-SERIAL", "Sync fun printer", "A1", "IDLE");
    let mut with_fun = input.clone();
    with_fun.device_features = Some(PrinterDeviceFeatures {
        bambu_fun_bits: Some(0x9000_0000_0000_4000),
        bambu_fun2_bits: Some(1),
    });
    handle_event(
        &state,
        tenant_id,
        agent_id,
        token,
        snapshot_event(tenant_id, agent_id, with_fun),
    )
    .await
    .unwrap();
    let PrinterEvent::PrinterSnapshot { printer } = receiver.recv().await.unwrap() else {
        panic!("expected printer snapshot")
    };
    assert_eq!(
        serde_json::to_value(printer).unwrap()["bambu_fun"],
        "9000000000004000"
    );

    let (_replacement, _replacement_sender) = connect_live(&state, vec![hello]).await.unwrap();
    let replacement = state
        .sessions()
        .current_token(tenant_id, agent_id)
        .await
        .unwrap();
    assert_ne!(token, replacement);
    handle_event(
        &state,
        tenant_id,
        agent_id,
        replacement,
        snapshot_event(tenant_id, agent_id, input.clone()),
    )
    .await
    .unwrap();
    let PrinterEvent::PrinterSnapshot { printer } = receiver.recv().await.unwrap() else {
        panic!("expected printer snapshot")
    };
    assert_eq!(
        serde_json::to_value(printer).unwrap()["bambu_fun"],
        Value::Null
    );

    handle_event(
        &state,
        tenant_id,
        agent_id,
        replacement,
        device_features_event(
            tenant_id,
            agent_id,
            "SYNC-FUN-SERIAL",
            Some(PrinterDeviceFeatures {
                bambu_fun_bits: Some(0),
                bambu_fun2_bits: None,
            }),
        ),
    )
    .await
    .unwrap();
    let PrinterEvent::PrinterSnapshot { printer } =
        tokio::time::timeout(std::time::Duration::from_secs(1), receiver.recv())
            .await
            .expect("feature-only update must publish printer snapshot")
            .unwrap()
    else {
        panic!("expected printer snapshot")
    };
    assert_eq!(serde_json::to_value(printer).unwrap()["bambu_fun"], "0");

    handle_event(
        &state,
        tenant_id,
        agent_id,
        replacement,
        device_features_event(tenant_id, agent_id, "SYNC-FUN-SERIAL", None),
    )
    .await
    .unwrap();
    let PrinterEvent::PrinterSnapshot { printer } =
        tokio::time::timeout(std::time::Duration::from_secs(1), receiver.recv())
            .await
            .expect("feature invalidation must publish printer snapshot")
            .unwrap()
    else {
        panic!("expected printer snapshot")
    };
    assert_eq!(
        serde_json::to_value(printer).unwrap()["bambu_fun"],
        Value::Null
    );
}

#[tokio::test]
async fn device_sync_snapshot_merges_partial_reports_and_preserves_order_and_raw_values() {
    let state = fixture_state().await;
    let _control_plane = start_control_plane(state.clone()).await;
    let (tenant_id, agent_id) = tenant_agent(&state).await;
    let token = register_test_session(&state, tenant_id, agent_id).await;
    let mut receiver = state.printer_events().subscribe(tenant_id).await;
    let initial = snapshot("SYNC-SERIAL", "Sync printer", "A1", "IDLE");
    let mut raw = initial.clone();
    raw.bambu_device_sync = Some(BambuDeviceSync {
        printer_type: Some("  Live Alias  ".to_owned()),
        home_flag: Some(4_294_967_295),
        nozzle_diameter: Some(NozzleDiameter::Number("0.42".to_owned())),
        nozzle_type: Some("N/A".to_owned()),
        flag3: Some(-1),
        extruder: Some(BambuExtruder {
            state: Some(0x8F732),
            info: Some(BambuExtruderEntries {
                entries: vec![
                    BambuExtruderInfo {
                        id: Some(1),
                        hnow: Some(-1),
                        snow: Some(-1),
                        stat: Some(0xABCD_ABCD),
                        info: Some(0),
                    },
                    BambuExtruderInfo {
                        id: Some(0),
                        hnow: Some(37),
                        snow: Some(0),
                        stat: Some(-2),
                        info: Some(8),
                    },
                ],
            }),
        }),
    });
    let mut delta = initial.clone();
    delta.bambu_device_sync = Some(BambuDeviceSync {
        extruder: Some(BambuExtruder {
            state: Some(0),
            info: None,
        }),
        nozzle_type: Some("  NEW  ".to_owned()),
        ..Default::default()
    });
    let mut clear = initial.clone();
    clear.bambu_device_sync = Some(BambuDeviceSync {
        extruder: Some(BambuExtruder {
            state: None,
            info: Some(BambuExtruderEntries::default()),
        }),
        nozzle_diameter: Some(NozzleDiameter::Text("0.0600".to_owned())),
        ..Default::default()
    });

    let mut projected = Vec::new();
    for input in [initial.clone(), raw, delta, initial, clear] {
        handle_event(
            &state,
            tenant_id,
            agent_id,
            token,
            snapshot_event(tenant_id, agent_id, input),
        )
        .await
        .unwrap();
        let PrinterEvent::PrinterSnapshot { printer } = receiver.recv().await.unwrap() else {
            panic!("expected printer snapshot")
        };
        projected.push(serde_json::to_value(printer).unwrap());
    }

    assert_eq!(projected[0]["extruder"], Value::Null);
    assert_eq!(projected[0]["bambu_fun"], Value::Null);
    assert_eq!(projected[0]["print"]["printer_type"], Value::Null);
    assert_eq!(projected[0]["print"]["nozzle_diameter"], Value::Null);
    assert_eq!(
        projected[1]["extruder"],
        json!({"state": 0x8F732, "info": [
            {"id": 1, "hnow": -1, "snow": -1, "stat": 0xABCD_ABCD_u64, "info": 0},
            {"id": 0, "hnow": 37, "snow": 0, "stat": -2, "info": 8}
        ]})
    );
    for update in &projected[2..4] {
        assert_eq!(update["extruder"]["state"], 0);
        assert_eq!(update["extruder"]["info"], projected[1]["extruder"]["info"]);
        assert_eq!(update["print"]["printer_type"], "  Live Alias  ");
        assert_eq!(update["print"]["home_flag"], 4_294_967_295_u64);
        assert_eq!(update["print"]["nozzle_diameter"], 0.42);
        assert_eq!(update["print"]["nozzle_type"], "  NEW  ");
        assert_eq!(update["print"]["flag3"], -1);
        assert_eq!(update["model"], "A1");
    }
    assert_eq!(projected[4]["extruder"], json!({"state": 0, "info": []}));
    assert_eq!(projected[4]["print"]["nozzle_diameter"], "0.0600");
}
