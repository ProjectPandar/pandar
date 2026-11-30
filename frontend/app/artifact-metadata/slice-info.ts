import type { ArtifactFilament, ArtifactPlate } from "../generated/hub-api-job";

export const MAX_PLATES = 64;
export const MAX_OBJECTS_PER_PLATE = 32;
export const MAX_FILAMENTS_PER_PLATE = 32;

export const PLATE_SOURCE_GCODE = 0;
export const PLATE_SOURCE_SLICE_INFO = 1;
export const PLATE_SOURCE_JSON = 2;
export const PLATE_SOURCE_THUMBNAIL = 3;

export type PlateSource =
  | typeof PLATE_SOURCE_GCODE
  | typeof PLATE_SOURCE_SLICE_INFO
  | typeof PLATE_SOURCE_JSON
  | typeof PLATE_SOURCE_THUMBNAIL;

export type PlateDraft = {
  metadata: ArtifactPlate;
  source: PlateSource;
};

export type MetadataDraft = {
  plates: Map<number, PlateDraft>;
  warnings: Set<string>;
};

export function ensurePlate(
  draft: MetadataDraft,
  plateId: number,
  source: PlateSource,
): PlateDraft | null {
  if (plateId <= 0) {
    return null;
  }
  const existing = draft.plates.get(plateId);
  if (existing) {
    if (source < existing.source) {
      existing.source = source;
    }
    return existing;
  }
  if (draft.plates.size >= MAX_PLATES) {
    draft.warnings.add("plate_limit_reached");
    return null;
  }
  const created: PlateDraft = {
    metadata: {
      plate_id: plateId,
      name: `Plate ${plateId}`,
      object_count: 0,
      objects: [],
      estimated_time_seconds: null,
      filament_weight_grams: null,
      filaments: [],
      has_thumbnail: false,
    },
    source,
  };
  draft.plates.set(plateId, created);
  return created;
}

export function pushObject(plate: ArtifactPlate, name: string): void {
  plate.object_count += 1;
  if (plate.objects.length < MAX_OBJECTS_PER_PLATE) {
    plate.objects.push(name);
  }
}

export function parsePositiveInt(value: string): number | null {
  if (!/^\d+$/.test(value)) {
    return null;
  }
  const num = Number(value);
  return Number.isSafeInteger(num) && num > 0 && num <= 0xffffffff ? num : null;
}

export function parseSliceInfo(contents: string, draft: MetadataDraft): void {
  const doc = parseXmlDocument(contents);
  if (!doc) {
    return;
  }

  const sliceObjects = new Set<number>();
  const plates = doc.getElementsByTagName("plate");
  for (let p = 0; p < plates.length; p++) {
    const plateEl = plates[p];
    let currentPlate: number | null = null;
    let filamentNozzleIds: Array<number | null> = [];

    const visit = (parent: Element) => {
      for (const child of Array.from(parent.children)) {
        const tag = child.tagName;
        if (tag === "metadata") {
          const key = child.getAttribute("key");
          const value = child.getAttribute("value");
          if (value !== null) {
            if (key === "index") {
              currentPlate = parsePositiveInt(value);
              if (currentPlate !== null) {
                ensurePlate(draft, currentPlate, PLATE_SOURCE_SLICE_INFO);
              }
            } else if (key === "prediction" && currentPlate !== null) {
              const plate = ensurePlate(
                draft,
                currentPlate,
                PLATE_SOURCE_SLICE_INFO,
              );
              if (plate && plate.metadata.estimated_time_seconds === null) {
                plate.metadata.estimated_time_seconds = parsePositiveInt(value);
              }
            } else if (key === "weight" && currentPlate !== null) {
              const plate = ensurePlate(
                draft,
                currentPlate,
                PLATE_SOURCE_SLICE_INFO,
              );
              if (plate && plate.metadata.filament_weight_grams === null) {
                plate.metadata.filament_weight_grams = parseFiniteNumber(value);
              }
            } else if (key === "filament_maps") {
              filamentNozzleIds = parseFilamentMaps(value);
            }
          }
        } else if (tag === "object" && currentPlate !== null) {
          const name = child.getAttribute("name");
          if (name && name.trim().length > 0) {
            const plate = ensurePlate(
              draft,
              currentPlate,
              PLATE_SOURCE_SLICE_INFO,
            );
            if (plate) {
              if (!sliceObjects.has(currentPlate)) {
                sliceObjects.add(currentPlate);
                plate.metadata.object_count = 0;
                plate.metadata.objects = [];
              }
              pushObject(plate.metadata, name);
            }
          }
        } else if (tag === "filament" && currentPlate !== null) {
          const plate = ensurePlate(
            draft,
            currentPlate,
            PLATE_SOURCE_SLICE_INFO,
          );
          if (plate) {
            if (plate.metadata.filaments.length >= MAX_FILAMENTS_PER_PLATE) {
              draft.warnings.add("filament_limit_reached");
            } else {
              const filamentId = child.getAttribute("id");
              const trayInfoIdx = child.getAttribute("tray_info_idx");
              const filamentType = child.getAttribute("type");
              const color = child.getAttribute("color");
              const usedG = child.getAttribute("used_g");
              const usedM = child.getAttribute("used_m");
              const parsedId =
                filamentId !== null ? parsePositiveInt(filamentId) : null;
              const nozzleId =
                parsedId !== null
                  ? (filamentNozzleIds[parsedId - 1] ?? null)
                  : null;
              const filament: ArtifactFilament = {
                filament_id: filamentId,
                tray_info_idx: trayInfoIdx ?? undefined,
                nozzle_id: nozzleId ?? undefined,
                filament_type: filamentType,
                color,
                used_grams: usedG !== null ? parseFiniteNumber(usedG) : null,
                used_meters: usedM !== null ? parseFiniteNumber(usedM) : null,
              };
              plate.metadata.filaments.push(filament);
            }
          }
        }
        visit(child);
      }
    };

    visit(plateEl);
  }
}

export function parseModelSettings(
  contents: string,
  draft: MetadataDraft,
): void {
  const doc = parseXmlDocument(contents);
  if (!doc) {
    return;
  }

  let pendingPlateId: number | null = null;
  const elements = doc.getElementsByTagName("metadata");
  for (let i = 0; i < elements.length; i++) {
    const el = elements[i];
    const key = el.getAttribute("key");
    const value = el.getAttribute("value");
    if (value === null) {
      continue;
    }
    if (key === "plater_id") {
      pendingPlateId = parsePositiveInt(value);
    } else if (
      key === "plater_name" &&
      pendingPlateId !== null &&
      value.trim().length > 0
    ) {
      const plate = ensurePlate(draft, pendingPlateId, PLATE_SOURCE_SLICE_INFO);
      if (plate) {
        plate.metadata.name = value;
      }
    }
  }
}

function parseXmlDocument(contents: string): Document | null {
  if (typeof DOMParser === "undefined") {
    return null;
  }
  const doc = new DOMParser().parseFromString(contents, "application/xml");
  if (doc.getElementsByTagName("parsererror").length > 0) {
    return null;
  }
  return doc;
}

function parseFiniteNumber(value: string): number | null {
  if (value.trim().length === 0) {
    return null;
  }
  const num = Number(value);
  return Number.isFinite(num) ? num : null;
}

function parseFilamentMaps(value: string): Array<number | null> {
  return value
    .trim()
    .split(/\s+/)
    .filter((token) => token.length > 0)
    .map((token) => {
      if (token === "1") return 1;
      if (token === "2") return 0;
      return null;
    });
}
