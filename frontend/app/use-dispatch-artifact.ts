"use client";

import { useRef, useState } from "react";

import { parseArtifactMetadata } from "./artifact-metadata/parse-3mf";
import type { Job } from "./dashboard-types";
import {
  maxArtifactBytes,
  type DispatchArtifactState,
  type MetadataPreviewState,
} from "./dispatch-artifact-field";

export function useDispatchArtifact(sourceJob?: Job | null) {
  const [plateId, setPlateId] = useState<number | null>(() =>
    sourcePlateId(sourceJob),
  );
  const [artifact, setArtifact] = useState<DispatchArtifactState>(() =>
    sourceArtifact(sourceJob),
  );
  const [metadataPreview, setMetadataPreview] = useState<MetadataPreviewState>(
    () => sourceMetadataPreview(sourceJob),
  );
  const previewRequestRef = useRef(0);

  const previewArtifact = async (file: File) => {
    const requestId = previewRequestRef.current + 1;
    previewRequestRef.current = requestId;
    setMetadataPreview({ state: "loading", metadata: null });
    const isStale = () => requestId !== previewRequestRef.current;

    try {
      const metadata = await parseArtifactMetadata(file);
      if (isStale()) {
        return;
      }
      const defaultPlate = metadata?.plates.find(
        (plate) => plate.plate_id === metadata.default_plate_id,
      );
      setPlateId(defaultPlate?.plate_id ?? metadata?.plates[0]?.plate_id ?? 1);
      setMetadataPreview(
        metadata
          ? { state: "ready", metadata }
          : { state: "unavailable", metadata: null },
      );
    } catch {
      if (isStale()) {
        return;
      }
      setPlateId(1);
      setMetadataPreview({ state: "error", metadata: null });
    }
  };

  const selectArtifact = (file: File | null) => {
    if (!file) {
      previewRequestRef.current += 1;
      setPlateId(null);
      setArtifact({ file: null, size: 0, state: "idle" });
      setMetadataPreview({ state: "idle", metadata: null });
      return;
    }

    if (file.size > maxArtifactBytes) {
      previewRequestRef.current += 1;
      setPlateId(null);
      setArtifact({ file, size: file.size, state: "too_large" });
      setMetadataPreview({ state: "idle", metadata: null });
      return;
    }

    setPlateId(null);
    setArtifact({ file, size: file.size, state: "ready" });
    void previewArtifact(file);
  };

  return {
    artifact,
    metadataPreview,
    plateId,
    selectArtifact,
    setPlateId,
  };
}

function sourcePlateId(sourceJob?: Job | null) {
  if (!sourceJob) return null;
  const metadata = sourceJob.artifact.metadata;
  return (
    metadata?.plates.find(
      (plate) => plate.plate_id === metadata.default_plate_id,
    )?.plate_id ??
    metadata?.plates[0]?.plate_id ??
    1
  );
}

function sourceArtifact(sourceJob?: Job | null): DispatchArtifactState {
  return sourceJob
    ? { file: null, size: sourceJob.artifact.size_bytes, state: "ready" }
    : { file: null, size: 0, state: "idle" };
}

function sourceMetadataPreview(sourceJob?: Job | null): MetadataPreviewState {
  if (!sourceJob) return { state: "idle", metadata: null };
  return sourceJob.artifact.metadata
    ? { state: "ready", metadata: sourceJob.artifact.metadata }
    : { state: "unavailable", metadata: null };
}
