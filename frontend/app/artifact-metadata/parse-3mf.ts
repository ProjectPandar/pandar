import type { ArtifactMetadata } from "../generated/hub-api-job";
import {
  ensurePlate,
  MAX_FILAMENTS_PER_PLATE,
  MAX_OBJECTS_PER_PLATE,
  type MetadataDraft,
  parseModelSettings,
  parsePositiveInt,
  parseSliceInfo,
  PLATE_SOURCE_GCODE,
  PLATE_SOURCE_JSON,
  PLATE_SOURCE_THUMBNAIL,
  pushObject,
} from "./slice-info";
import { readZipDirectory } from "./zip-reader";

const MAX_ZIP_ENTRIES = 512;
const MAX_METADATA_FILE_BYTES = 1024 * 1024;
const MAX_TOTAL_METADATA_BYTES = 4 * 1024 * 1024;

export async function parseArtifactMetadata(
  file: File,
): Promise<ArtifactMetadata | null> {
  if (!is3mfCandidate(file.name, file.type)) {
    return null;
  }

  const archive = await readZipDirectory(file, MAX_ZIP_ENTRIES);
  if (!archive) {
    return null;
  }

  const draft: MetadataDraft = {
    plates: new Map(),
    warnings: new Set(),
  };
  if (archive.truncated) {
    draft.warnings.add("zip_entry_limit_reached");
  }

  let totalRead = 0;
  for (const entry of archive.entries) {
    if (!isAllowedMetadataName(entry.name)) {
      continue;
    }

    const gcodePlateId = plateIdFromName(entry.name, ".gcode");
    if (gcodePlateId !== null) {
      ensurePlate(draft, gcodePlateId, PLATE_SOURCE_GCODE);
      continue;
    }

    const pngPlateId = plateIdFromName(entry.name, ".png");
    if (pngPlateId !== null) {
      const plate = ensurePlate(draft, pngPlateId, PLATE_SOURCE_THUMBNAIL);
      if (plate) {
        plate.metadata.has_thumbnail = true;
      }
      continue;
    }

    if (entry.uncompressedSize > MAX_METADATA_FILE_BYTES) {
      draft.warnings.add("metadata_file_too_large");
      continue;
    }
    if (totalRead + entry.uncompressedSize > MAX_TOTAL_METADATA_BYTES) {
      draft.warnings.add("metadata_total_limit_reached");
      continue;
    }

    const remainingBudget = Math.min(
      MAX_METADATA_FILE_BYTES,
      MAX_TOTAL_METADATA_BYTES - totalRead,
    );
    const contents = await archive.readEntryText(entry, remainingBudget);
    if (contents === null) {
      continue;
    }
    totalRead += utf8ByteLength(contents);

    if (entry.name === "Metadata/slice_info.config") {
      parseSliceInfo(contents, draft);
    } else if (entry.name === "Metadata/model_settings.config") {
      parseModelSettings(contents, draft);
    } else {
      const jsonPlateId = plateIdFromName(entry.name, ".json");
      if (jsonPlateId !== null) {
        parsePlateJson(jsonPlateId, contents, draft);
      }
    }
  }

  if (draft.plates.size === 0) {
    return null;
  }

  const sortedDrafts = [...draft.plates.values()].sort(
    (left, right) => left.metadata.plate_id - right.metadata.plate_id,
  );
  let defaultDraft = sortedDrafts[0];
  for (const candidate of sortedDrafts) {
    if (
      candidate.source < defaultDraft.source ||
      (candidate.source === defaultDraft.source &&
        candidate.metadata.plate_id < defaultDraft.metadata.plate_id)
    ) {
      defaultDraft = candidate;
    }
  }

  const plates = sortedDrafts.map((entry) => {
    entry.metadata.objects = entry.metadata.objects.slice(
      0,
      MAX_OBJECTS_PER_PLATE,
    );
    entry.metadata.filaments = entry.metadata.filaments.slice(
      0,
      MAX_FILAMENTS_PER_PLATE,
    );
    if (!entry.metadata.name) {
      entry.metadata.name = `Plate ${entry.metadata.plate_id}`;
    }
    return entry.metadata;
  });

  return {
    source: "bambu_3mf",
    display_name: displayNameFromFilename(file.name),
    default_plate_id: defaultDraft?.metadata.plate_id ?? null,
    plate_count: plates.length,
    plates,
    warnings: [...draft.warnings].sort(),
  };
}

function is3mfCandidate(filename: string, contentType: string): boolean {
  const lower = filename.toLowerCase();
  return (
    lower.endsWith(".3mf") ||
    lower.endsWith(".gcode.3mf") ||
    contentType.toLowerCase() === "model/3mf"
  );
}

export function displayNameFromFilename(filename: string): string {
  const basename = filename.split(/[/\\]/).pop()?.trim() ?? filename.trim();
  const lower = basename.toLowerCase();
  for (const suffix of [".gcode.3mf", ".3mf", ".gcode"]) {
    if (lower.endsWith(suffix)) {
      const stem = basename.slice(0, basename.length - suffix.length).trim();
      if (stem.length > 0) {
        return stem;
      }
    }
  }
  return basename.length > 0 ? basename : "artifact";
}

function isAllowedMetadataName(name: string): boolean {
  if (
    !name.startsWith("Metadata/") ||
    name.includes("..") ||
    name.startsWith("/")
  ) {
    return false;
  }
  return (
    name === "Metadata/slice_info.config" ||
    name === "Metadata/model_settings.config" ||
    plateIdFromName(name, ".json") !== null ||
    plateIdFromName(name, ".png") !== null ||
    plateIdFromName(name, ".gcode") !== null
  );
}

function plateIdFromName(name: string, suffix: string): number | null {
  if (!name.startsWith("Metadata/plate_") || !name.endsWith(suffix)) {
    return null;
  }
  const value = name.slice(
    "Metadata/plate_".length,
    name.length - suffix.length,
  );
  return parsePositiveInt(value);
}

function parsePlateJson(
  plateId: number,
  contents: string,
  draft: MetadataDraft,
): void {
  let parsed: unknown;
  try {
    parsed = JSON.parse(contents);
  } catch {
    return;
  }
  if (!parsed || typeof parsed !== "object") {
    return;
  }
  const bboxObjects = (parsed as { bbox_objects?: unknown }).bbox_objects;
  if (!Array.isArray(bboxObjects)) {
    return;
  }
  const plate = ensurePlate(draft, plateId, PLATE_SOURCE_JSON);
  if (!plate || plate.metadata.object_count > 0) {
    return;
  }
  for (const item of bboxObjects) {
    if (
      item &&
      typeof item === "object" &&
      typeof (item as { name?: unknown }).name === "string"
    ) {
      const name = (item as { name: string }).name;
      if (name.trim().length > 0) {
        pushObject(plate.metadata, name);
      }
    }
  }
}

function utf8ByteLength(value: string): number {
  return new TextEncoder().encode(value).byteLength;
}
