use axum::http::StatusCode;

use crate::{artifacts::metadata::ArtifactMetadata, routes::ApiError};

pub(super) async fn parsed_artifact_metadata(
    filename: &str,
    content_type: &str,
    path: &std::path::Path,
) -> Result<Option<ArtifactMetadata>, ApiError> {
    match crate::artifacts::metadata::parse_artifact_metadata(filename, content_type, path) {
        Ok(metadata) => Ok(metadata),
        Err(err) => {
            tracing::warn!(
                error = %super::redact_artifact_error(&format!("{err:#}")),
                "failed to parse artifact metadata"
            );
            Ok(None)
        }
    }
}

pub(super) fn artifact_metadata_json(
    metadata: Option<&ArtifactMetadata>,
) -> Result<Option<String>, ApiError> {
    metadata
        .map(serde_json::to_string)
        .transpose()
        .map_err(|err| {
            tracing::error!(
                error = %format!("{err:#}"),
                "failed to serialize artifact metadata"
            );
            ApiError::new(StatusCode::INTERNAL_SERVER_ERROR, "internal_server_error")
        })
}
