use super::*;
use pandar_agent::machine::{
    BambuPrinterEndpoint,
    mqtt::{BambuMqttTransport, PublishedMqttCommand, refresh_printer_materials},
};
use pandar_protocol::agent::v1::PrinterMaterialsSnapshot;
use serde_json::json;
use std::time::Duration;
use tokio::sync::mpsc::Sender;

#[tokio::test]
async fn printer_events_websocket_receives_snapshot_from_grpc_stream() {
    let state = state().await;
    let _control_plane = start_control_plane(state.clone()).await;
    let app = router(state.clone());
    let tenant = state.tenants().create("acme", "Acme Labs").await.unwrap();
    let token = auth_token_for_role(
        &state,
        &tenant.id.to_string(),
        crate::repositories::UserRole::Viewer,
        "ws-token",
    )
    .await;
    let agent = state
        .agents()
        .create(tenant.id, "shop-agent")
        .await
        .unwrap();
    state
        .agents()
        .rotate_credential(
            tenant.id,
            agent.id,
            TEST_AGENT_CREDENTIAL,
            test_audit_actor(),
        )
        .await
        .unwrap();
    let http_addr = serve_http(app.clone()).await;
    let grpc_addr = serve_grpc(state).await;
    let mut request = format!(
        "ws://{http_addr}/api/v1/tenants/{}/printer-events",
        tenant.id
    )
    .into_client_request()
    .unwrap();
    request
        .headers_mut()
        .insert("Authorization", format!("Bearer {token}").parse().unwrap());
    let (mut ws, _) = tokio_tungstenite::connect_async(request).await.unwrap();
    let (sender, receiver) = tokio::sync::mpsc::channel(8);
    sender.send(hello_event(tenant.id, agent.id)).await.unwrap();
    let mut client = AgentControlClient::connect(format!("http://{grpc_addr}"))
        .await
        .unwrap();
    let stream = client
        .reverse_connect(ReceiverStream::new(receiver))
        .await
        .unwrap()
        .into_inner();
    sender
        .send(snapshot_event(tenant.id, agent.id))
        .await
        .unwrap();

    let message = ws.next().await.unwrap().unwrap();
    let body = decode_ws_message::<WebSocketPrinterEvent>(message);
    let WebSocketPrinterEvent::PrinterSnapshot { printer } = body else {
        panic!("expected printer snapshot websocket event");
    };
    assert_eq!(printer.tenant_id, tenant.id.to_string());
    assert_eq!(printer.agent_id, agent.id.to_string());
    assert_eq!(printer.serial_number, "SN-001");
    assert_eq!(
        printer.compatibility.normalized_model.as_deref(),
        Some("X1C")
    );
    assert_eq!(
        printer.compatibility.features.dual_nozzle,
        pandar_core::Capability::Unsupported
    );
    assert_eq!(
        printer
            .compatibility
            .print_options
            .flow_calibration
            .as_ref()
            .map(|option| option.default_mode),
        Some(pandar_core::PrintCalibrationMode::On)
    );
    assert_eq!(
        printer.chamber_target_temperature_celsius.as_deref(),
        Some("45")
    );

    let endpoint = BambuPrinterEndpoint {
        host: "192.0.2.10".into(),
        serial: printer.serial_number,
        access_code: String::new(),
        model: None,
        name: None,
    };
    let old_patch = json!({
        "type": "printer_material_patch", "observed_at": "2026-01-01T00:00:00Z",
        "ams_units": [{"unit_id": "0", "trays": [{"tray_id": "0", "type": "PLA"}]}],
        "external_spools": [{"external_id": "254", "tray_id": "0", "type": "PETG"}]
    });
    send_materials(
        &sender,
        tenant.id,
        agent.id,
        &endpoint.serial,
        old_patch.to_string(),
    )
    .await;
    let old = next_materials(&mut ws).await;
    assert_eq!(
        old.pointer("/ams_units/0/trays/0/color_type"),
        Some(&Value::Null)
    );
    assert_eq!(
        old.pointer("/external_spools/0/color_type"),
        Some(&Value::Null)
    );
    for tray in [&old["ams_units"][0]["trays"][0], &old["external_spools"][0]] {
        assert_eq!(tray.get("vendor"), Some(&Value::Null));
        assert_eq!(tray.get("sub_type"), Some(&Value::Null));
    }

    for report in [
        json!({"vt_tray": {"id": 254, "ctype": 2}}),
        json!({"vt_tray": {"id": 254, "ctype": "0"}}),
    ] {
        let patch = mqtt_material_patch(&endpoint, report).await;
        send_materials(&sender, tenant.id, agent.id, &endpoint.serial, patch).await;
        assert_eq!(
            next_materials(&mut ws).await["external_spools"][0]["color_type"],
            2
        );
    }

    let full = json!({
        "ams": {"tray_exist_bits": "13", "ams": [
            {"id": 0, "info": "1", "tray": [{"id": 0, "ctype": 0, "cols": ["112233FF", "445566FF"]}, {"id": 1, "ctype": "bad"}]},
            {"id": 1, "info": "101", "tray": [{"id": 0, "ctype": 1}]}
        ]},
        "vir_slot": [{"id": 254, "ctype": 1}, {"id": 255, "ctype": 2}]
    });
    let partial = json!({"ams": {"ams": [
        {"id": 0, "tray": [{"id": 0, "ctype": {"invalid": 2}}, {"id": 1, "ctype": 1.5}]},
        {"id": 1, "tray": [{"id": 0, "tray_type": "PLA"}]}
    ]}});
    let empty = json!({"ams": {"tray_exist_bits": "12", "ams": [{"id": 0, "info": "1", "tray": [{"id": 0, "ctype": 2}]}]}, "vir_slot": []});
    let refill = json!({"ams": {"tray_exist_bits": "13", "ams": [{"id": 0, "tray": [{"id": 0, "tray_type": "PETG"}]}]}});
    for (report, expected_type, exists, external_types) in [
        (full, json!(0), true, vec![1, 2]),
        (partial, json!(0), true, vec![1, 2]),
        (empty, Value::Null, false, vec![]),
        (refill, Value::Null, true, vec![]),
    ] {
        let patch = mqtt_material_patch(&endpoint, report).await;
        send_materials(&sender, tenant.id, agent.id, &endpoint.serial, patch).await;
        let materials = next_materials(&mut ws).await;
        let right = &materials["ams_units"][0];
        let left = &materials["ams_units"][1];
        assert_eq!(right["toolhead"], "R");
        assert_eq!(right["trays"][0]["exists"], exists);
        assert_eq!(right["trays"][0].get("color_type"), Some(&expected_type));
        assert_eq!(right["trays"][1].get("color_type"), Some(&Value::Null));
        assert_eq!(left["toolhead"], "L");
        assert_eq!(left["trays"][0]["color_type"], 1);
        let spools = materials["external_spools"].as_array().unwrap();
        assert_eq!(spools.len(), external_types.len());
        for (spool, expected) in spools.iter().zip(external_types) {
            assert_eq!(spool["color_type"], expected);
        }

        let path = format!("/api/v1/tenants/{}/printers", tenant.id);
        let (status, list) = request_as(app.clone(), Method::GET, &path, None, &token).await;
        assert_eq!(status, StatusCode::OK);
        let printer = &list["printers"][0];
        assert_eq!(printer["materials"], materials);
        let id = printer["id"].as_str().unwrap();
        let (status, detail) = request_as(
            app.clone(),
            Method::GET,
            &format!("{path}/{id}"),
            None,
            &token,
        )
        .await;
        assert_eq!(status, StatusCode::OK);
        assert_eq!(detail["materials"], materials);
    }
    drop(stream);
}

struct Report(Value);

#[async_trait::async_trait]
impl BambuMqttTransport for Report {
    async fn subscribe(&self, _: &str) -> anyhow::Result<()> {
        Ok(())
    }
    async fn publish(&self, _: PublishedMqttCommand) -> anyhow::Result<()> {
        Ok(())
    }
    async fn next_report(&self, _: Duration) -> anyhow::Result<Value> {
        Ok(self.0.clone())
    }
}

async fn mqtt_material_patch(endpoint: &BambuPrinterEndpoint, print: Value) -> String {
    refresh_printer_materials(
        &Report(json!({"print": print})),
        endpoint,
        None,
        Duration::from_secs(1),
    )
    .await
    .unwrap()
    .printer_materials_json
}

async fn send_materials(
    sender: &Sender<AgentEvent>,
    tenant: TenantId,
    agent: AgentId,
    serial: &str,
    patch: String,
) {
    sender
        .send(AgentEvent {
            tenant_id: tenant.to_string(),
            agent_id: agent.to_string(),
            event_id: String::new(),
            event: Some(agent_event::Event::PrinterMaterialsSnapshot(
                PrinterMaterialsSnapshot {
                    serial: serial.to_owned(),
                    printer_id: String::new(),
                    printer_materials_json: patch,
                },
            )),
        })
        .await
        .unwrap();
}

async fn next_materials(
    ws: &mut (
             impl tokio_stream::Stream<Item = Result<Message, tokio_tungstenite::tungstenite::Error>>
             + Unpin
         ),
) -> Value {
    let message = tokio::time::timeout(Duration::from_secs(3), ws.next())
        .await
        .unwrap()
        .unwrap()
        .unwrap();
    let body = decode_ws_message::<Value>(message);
    assert_eq!(body["type"], "printer_snapshot");
    body["printer"]["materials"].clone()
}

#[tokio::test]
async fn printer_events_websocket_receives_job_progress_from_grpc_stream() {
    let state = state().await;
    let _control_plane = start_control_plane(state.clone()).await;
    let app = router(state.clone());
    let tenant = state.tenants().create("acme", "Acme Labs").await.unwrap();
    let token = auth_token_for_role(
        &state,
        &tenant.id.to_string(),
        crate::repositories::UserRole::Viewer,
        "job-progress-ws-token",
    )
    .await;
    let agent = state
        .agents()
        .create(tenant.id, "shop-agent")
        .await
        .unwrap();
    state
        .agents()
        .rotate_credential(
            tenant.id,
            agent.id,
            TEST_AGENT_CREDENTIAL,
            test_audit_actor(),
        )
        .await
        .unwrap();
    let printer_id = insert_printer_fixture(state.database(), tenant.id, agent.id)
        .await
        .unwrap();
    let created = state
        .jobs()
        .create_print_job(CreatePrintJob {
            tenant_id: tenant.id,
            printer_id: printer_id.clone(),
            agent_id: agent.id,
            artifact: crate::repositories::PrintArtifactInput {
                id: JOB_PROGRESS_ARTIFACT_ID.to_string(),
                filename: "plate.3mf".to_string(),
                content_type: "model/3mf".to_string(),
                size_bytes: 3,
                storage_path: format!("{}/{JOB_PROGRESS_ARTIFACT_ID}/plate.3mf", tenant.id),
                metadata_json: None,
            },
            options: crate::repositories::PrintExecutionOptions {
                plate_id: 1,
                use_ams: true,
                auto_bed_leveling: pandar_core::PrintCalibrationMode::Off,
                bed_leveling: false,
                flow_cali: false,
                auto_flow_cali: pandar_core::PrintCalibrationMode::Off,
                auto_offset_cali: pandar_core::PrintCalibrationMode::Off,
                timelapse: true,
                ams_mapping_json: None,
                ams_mapping2_json: None,
                ams_mapping_info_json: None,
            },
        })
        .await
        .unwrap();
    let http_addr = serve_http(app).await;
    let grpc_addr = serve_grpc(state).await;
    let mut request = format!(
        "ws://{http_addr}/api/v1/tenants/{}/printer-events",
        tenant.id
    )
    .into_client_request()
    .unwrap();
    request
        .headers_mut()
        .insert("Authorization", format!("Bearer {token}").parse().unwrap());
    let (mut ws, _) = tokio_tungstenite::connect_async(request).await.unwrap();
    let (sender, receiver) = tokio::sync::mpsc::channel(8);
    sender.send(hello_event(tenant.id, agent.id)).await.unwrap();
    let mut client = AgentControlClient::connect(format!("http://{grpc_addr}"))
        .await
        .unwrap();
    let stream = client
        .reverse_connect(ReceiverStream::new(receiver))
        .await
        .unwrap()
        .into_inner();
    sender
        .send(print_report_event(
            tenant.id,
            agent.id,
            format!("serial-{printer_id}"),
            created.job.id.to_string(),
            created.artifact.id,
        ))
        .await
        .unwrap();

    let message = ws.next().await.unwrap().unwrap();
    let body = decode_ws_message::<WebSocketPrinterEvent>(message);
    let WebSocketPrinterEvent::JobProgress { job } = body else {
        panic!("expected job progress websocket event");
    };
    assert_eq!(job.id, created.job.id.to_string());
    assert!(
        job.status == "queued" || job.status == "sent",
        "unexpected dispatch status: {}",
        job.status
    );
    assert_eq!(job.print.status, "running");
    assert_eq!(job.print.progress_percent, Some(66));
    drop(stream);
}
