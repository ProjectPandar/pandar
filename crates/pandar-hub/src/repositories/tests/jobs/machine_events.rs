use super::*;

#[tokio::test]
async fn standing_hms_print_error_and_unchanged_progress_do_not_flood_machine_events() {
    let (database, tenants, agents, _, _, jobs) = repositories().await;
    let tenant = tenants.create("acme", "Acme Labs").await.unwrap();
    let agent = agents.create(tenant.id, "agent").await.unwrap();
    let printer_id =
        crate::repositories::test_helpers::insert_printer_fixture(&database, tenant.id, agent.id)
            .await
            .unwrap();
    let standing_hms = Some(vec![crate::repositories::PrinterHms {
        attr: 50_341_376,
        code: 0x10008,
    }]);

    for second in 0..5 {
        let applied = jobs
            .apply_print_report(ApplyPrintReport {
                job_id: None,
                artifact_id: None,
                subtask_id: None,
                gcode_file: None,
                hms: standing_hms.clone(),
                diagnostics: vec![diagnostic("hms", "10008", "")],
                observed_at: format!("2026-11-28T00:00:0{second}Z"),
                ..report_input(tenant.id, agent.id, &printer_id, None, None, "IDLE")
            })
            .await
            .unwrap();
        assert_eq!(applied.inserted_printer_events, second == 0);
    }
    assert_eq!(machine_event_count(&database).await, 1);

    // Clear the standing HMS, then raise the same code again: reappearance is recorded once.
    jobs.apply_print_report(ApplyPrintReport {
        job_id: None,
        artifact_id: None,
        subtask_id: None,
        gcode_file: None,
        hms: Some(Vec::new()),
        diagnostics: Vec::new(),
        observed_at: "2026-11-28T00:00:10Z".to_owned(),
        ..report_input(tenant.id, agent.id, &printer_id, None, None, "IDLE")
    })
    .await
    .unwrap();
    let reappeared = jobs
        .apply_print_report(ApplyPrintReport {
            job_id: None,
            artifact_id: None,
            subtask_id: None,
            gcode_file: None,
            hms: standing_hms,
            diagnostics: vec![diagnostic("hms", "10008", "")],
            observed_at: "2026-11-28T00:00:11Z".to_owned(),
            ..report_input(tenant.id, agent.id, &printer_id, None, None, "IDLE")
        })
        .await
        .unwrap();
    assert!(reappeared.inserted_printer_events);
    assert_eq!(machine_event_count(&database).await, 2);

    // Standing print_error and legacy "0" sentinel do not flood machine_events.
    for second in 20..23 {
        jobs.apply_print_report(ApplyPrintReport {
            job_id: None,
            artifact_id: None,
            subtask_id: None,
            gcode_file: None,
            print_error: Some(42),
            diagnostics: vec![
                diagnostic("print_error", "42", "nozzle error"),
                PrintReportDiagnostic {
                    kind: "print_error".to_owned(),
                    severity: "error".to_owned(),
                    code: None,
                    message: "0".to_owned(),
                    payload_json: "0".to_owned(),
                },
            ],
            observed_at: format!("2026-11-28T00:00:{second}Z"),
            ..report_input(tenant.id, agent.id, &printer_id, None, None, "RUNNING")
        })
        .await
        .unwrap();
    }
    assert_eq!(machine_event_count(&database).await, 3);

    // Unchanged or same-10%-bucket job progress with advancing observed_at does not flood.
    let created = jobs
        .create_print_job(create_input(tenant.id, agent.id, &printer_id, "artifact-1"))
        .await
        .unwrap();
    for (index, (percent, layer)) in [(42, 3), (42, 4), (43, 5), (49, 6)].into_iter().enumerate() {
        let applied = jobs
            .apply_print_report(ApplyPrintReport {
                percent: Some(percent),
                current_layer: Some(layer),
                observed_at: format!("2026-11-28T00:00:3{index}Z"),
                ..report_input(
                    tenant.id,
                    agent.id,
                    &printer_id,
                    Some(created.job.id),
                    None,
                    "RUNNING",
                )
            })
            .await
            .unwrap();
        assert_eq!(applied.inserted_job_events, index == 0);
    }
    let next_bucket = jobs
        .apply_print_report(ApplyPrintReport {
            percent: Some(50),
            observed_at: "2026-11-28T00:00:35Z".to_owned(),
            ..report_input(
                tenant.id,
                agent.id,
                &printer_id,
                Some(created.job.id),
                None,
                "RUNNING",
            )
        })
        .await
        .unwrap();
    assert!(next_bucket.inserted_job_events);
    assert_eq!(machine_event_count(&database).await, 5);

    // Unsupported diagnostic kinds (e.g. Moonraker klippy_state) do not fail CHECK constraints,
    // unstructured printer errors dedupe per UTC hour, and oversized payloads are compacted.
    let oversized_payload = format!(r#"{{"raw_print":"{}"}}"#, "x".repeat(4096));
    for second in 40..43 {
        jobs.apply_print_report(ApplyPrintReport {
            job_id: None,
            artifact_id: None,
            subtask_id: None,
            gcode_file: None,
            print_error: None,
            diagnostics: vec![
                PrintReportDiagnostic {
                    kind: "klippy_state".to_owned(),
                    severity: "error".to_owned(),
                    code: Some("shutdown".to_owned()),
                    message: "MCU shutdown".to_owned(),
                    payload_json: "null".to_owned(),
                },
                PrintReportDiagnostic {
                    kind: "print_error".to_owned(),
                    severity: "error".to_owned(),
                    code: None,
                    message: "Heater extruder not heating at expected rate".to_owned(),
                    payload_json: oversized_payload.clone(),
                },
            ],
            observed_at: format!("2026-11-28T00:00:{second}Z"),
            ..report_input(tenant.id, agent.id, &printer_id, None, None, "FAILED")
        })
        .await
        .unwrap();
    }
    assert_eq!(machine_event_count(&database).await, 6);
    let Database::Sqlite(pool) = &database else {
        panic!("expected SQLite database");
    };
    let stored_payload: String = sqlx::query_scalar(
        "SELECT payload_json FROM machine_events WHERE message = 'Heater extruder not heating at expected rate'",
    )
    .fetch_one(pool)
    .await
    .unwrap();
    assert!(stored_payload.contains(r#""truncated":true"#));
    assert!(stored_payload.len() < 128);
}
