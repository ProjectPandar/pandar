use anyhow::Context;
use sea_orm::{ConnectionTrait, DatabaseBackend, EntityTrait, QuerySelect, Statement};

use crate::{db::Database, entities::printers};

pub(crate) const MACHINE_EVENT_DELETE_BATCH_SIZE: u64 = 5_000;
pub(crate) const MAX_MACHINE_EVENTS_PER_PRINTER: u64 = 1_000;

const TRIM_PRINTER_EXCESS_BATCH_SQLITE: &str = "\
DELETE FROM machine_events
WHERE id IN (
    SELECT id FROM machine_events
    WHERE printer_id = ?1
    ORDER BY created_at DESC, id DESC
    LIMIT ?2 OFFSET ?3
)";

const TRIM_PRINTER_EXCESS_BATCH_POSTGRES: &str = "\
DELETE FROM machine_events
WHERE id IN (
    SELECT id FROM machine_events
    WHERE printer_id = $1
    ORDER BY created_at DESC, id DESC
    LIMIT $2 OFFSET $3
)";

const DELETE_PRINTER_BATCH_SQLITE: &str = "\
DELETE FROM machine_events
WHERE id IN (
    SELECT id FROM machine_events
    WHERE printer_id = ?1
    LIMIT ?2
)";

const DELETE_PRINTER_BATCH_POSTGRES: &str = "\
DELETE FROM machine_events
WHERE id IN (
    SELECT id FROM machine_events
    WHERE printer_id = $1
    LIMIT $2
)";

const PURGE_EXPIRED_BATCH_SQLITE: &str = "\
DELETE FROM machine_events
WHERE id IN (
    SELECT id FROM machine_events
    WHERE created_at < ?1
    LIMIT ?2
)";

const PURGE_EXPIRED_BATCH_POSTGRES: &str = "\
DELETE FROM machine_events
WHERE id IN (
    SELECT id FROM machine_events
    WHERE created_at < $1
    LIMIT $2
)";

pub(crate) async fn delete_for_printer_in_batches(
    database: &Database,
    printer_id: &str,
    batch_size: u64,
) -> anyhow::Result<u64> {
    delete_in_batches(
        database,
        DELETE_PRINTER_BATCH_SQLITE,
        DELETE_PRINTER_BATCH_POSTGRES,
        printer_id,
        batch_size,
        "printer machine event delete",
    )
    .await
}

pub(crate) async fn purge_older_than_in_batches(
    database: &Database,
    cutoff: &str,
    batch_size: u64,
) -> anyhow::Result<u64> {
    delete_in_batches(
        database,
        PURGE_EXPIRED_BATCH_SQLITE,
        PURGE_EXPIRED_BATCH_POSTGRES,
        cutoff,
        batch_size,
        "machine event retention cleanup",
    )
    .await
}

async fn delete_in_batches(
    database: &Database,
    sqlite_sql: &'static str,
    postgres_sql: &'static str,
    filter_value: &str,
    batch_size: u64,
    context_label: &'static str,
) -> anyhow::Result<u64> {
    let batch_size_i64 =
        i64::try_from(batch_size).context("machine event delete batch size exceeds i64")?;
    let mut total = 0_u64;
    loop {
        let tx = database
            .begin_write_transaction()
            .await
            .with_context(|| format!("failed to begin {context_label} batch transaction"))?;
        let backend = tx.get_database_backend();
        let sql = match backend {
            DatabaseBackend::Postgres => postgres_sql,
            _ => sqlite_sql,
        };
        let result = tx
            .execute_raw(Statement::from_sql_and_values(
                backend,
                sql,
                [filter_value.into(), batch_size_i64.into()],
            ))
            .await
            .with_context(|| format!("failed to execute {context_label} batch"))?;
        tx.commit()
            .await
            .with_context(|| format!("failed to commit {context_label} batch transaction"))?;
        let deleted = result.rows_affected();
        total += deleted;
        if deleted < batch_size {
            return Ok(total);
        }
        tokio::task::yield_now().await;
    }
}

pub(crate) async fn trim_per_printer_excess_in_batches(
    database: &Database,
    max_per_printer: u64,
    batch_size: u64,
) -> anyhow::Result<u64> {
    let max_per_printer_i64 =
        i64::try_from(max_per_printer).context("max machine events per printer exceeds i64")?;
    let batch_size_i64 =
        i64::try_from(batch_size).context("machine event delete batch size exceeds i64")?;
    let connection = database.sea_orm_connection();
    let printer_ids: Vec<String> = printers::Entity::find()
        .select_only()
        .column(printers::Column::Id)
        .into_tuple()
        .all(&connection)
        .await
        .context("failed to list printers for machine event cap trim")?;

    let mut total = 0_u64;
    for printer_id in printer_ids {
        loop {
            let tx = database
                .begin_write_transaction()
                .await
                .context("failed to begin machine event cap trim transaction")?;
            let backend = tx.get_database_backend();
            let sql = match backend {
                DatabaseBackend::Postgres => TRIM_PRINTER_EXCESS_BATCH_POSTGRES,
                _ => TRIM_PRINTER_EXCESS_BATCH_SQLITE,
            };
            let result = tx
                .execute_raw(Statement::from_sql_and_values(
                    backend,
                    sql,
                    [
                        printer_id.as_str().into(),
                        batch_size_i64.into(),
                        max_per_printer_i64.into(),
                    ],
                ))
                .await
                .context("failed to execute machine event cap trim batch")?;
            tx.commit()
                .await
                .context("failed to commit machine event cap trim transaction")?;
            let deleted = result.rows_affected();
            total += deleted;
            if deleted < batch_size {
                break;
            }
            tokio::task::yield_now().await;
        }
    }

    Ok(total)
}
