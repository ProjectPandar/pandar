import { describe, expect, it } from "vitest";

import { parseArtifactMetadata } from "./parse-3mf";
import { build3mfFile } from "./zip.test-utils";

describe("parseArtifactMetadata", () => {
  it("returns null for non-3mf and malformed zip files", async () => {
    const gcode = new File(["G1 X1"], "plain.gcode", {
      type: "application/octet-stream",
    });
    expect(await parseArtifactMetadata(gcode)).toBeNull();

    const broken = new File(["not a zip"], "plate.3mf", { type: "model/3mf" });
    expect(await parseArtifactMetadata(broken)).toBeNull();
  });

  it("extracts plate estimates, objects, and filaments from deflate-compressed slice_info.config", async () => {
    const file = build3mfFile("../Project File.gcode.3mf", [
      {
        name: "Metadata/slice_info.config",
        deflate: true,
        content: `
          <config>
            <plate>
              <metadata key="index" value="2"/>
              <metadata key="prediction" value="3600"/>
              <metadata key="weight" value="18.5"/>
              <object name="body"/>
              <object name="lid"/>
              <filament id="1" tray_info_idx="GFA00" type="PLA" color="#ffffff" used_g="18.5" used_m="6.2"/>
            </plate>
          </config>
        `,
      },
    ]);

    const metadata = await parseArtifactMetadata(file);
    expect(metadata).toEqual({
      source: "bambu_3mf",
      display_name: "Project File",
      default_plate_id: 2,
      plate_count: 1,
      warnings: [],
      plates: [
        {
          plate_id: 2,
          name: "Plate 2",
          estimated_time_seconds: 3600,
          filament_weight_grams: 18.5,
          object_count: 2,
          objects: ["body", "lid"],
          has_thumbnail: false,
          filaments: [
            {
              filament_id: "1",
              tray_info_idx: "GFA00",
              nozzle_id: undefined,
              filament_type: "PLA",
              color: "#ffffff",
              used_grams: 18.5,
              used_meters: 6.2,
            },
          ],
        },
      ],
    });
  });

  it("maps filament_maps to cloud nozzle_id per plate", async () => {
    const file = build3mfFile("dual.gcode.3mf", [
      {
        name: "Metadata/slice_info.config",
        deflate: true,
        content: `
          <config>
            <plate>
              <metadata key="index" value="1"/>
              <metadata key="filament_maps" value="1 2 invalid"/>
              <filament id="1" type="PLA" color="#000000"/>
              <filament id="2" type="PETG" color="#ffffff"/>
              <filament id="3" type="ABS" color="#ff0000"/>
            </plate>
            <plate>
              <metadata key="index" value="2"/>
              <filament id="1" type="PLA" color="#000000"/>
            </plate>
          </config>
        `,
      },
    ]);

    const metadata = await parseArtifactMetadata(file);
    expect(metadata?.plates[0].filaments.map((f) => f.nozzle_id ?? null)).toEqual([
      1,
      0,
      null,
    ]);
    expect(metadata?.plates[1].filaments.map((f) => f.nozzle_id ?? null)).toEqual([
      null,
    ]);
  });

  it("applies model_settings plate names and source precedence for default_plate_id", async () => {
    const file = build3mfFile("part.3mf", [
      { name: "Metadata/plate_9.png", content: "" },
      {
        name: "Metadata/plate_7.json",
        content: JSON.stringify({ bbox_objects: [{ name: "json_obj" }] }),
      },
      {
        name: "Metadata/slice_info.config",
        content:
          '<config><plate><metadata key="index" value="5"/><metadata key="prediction" value="1"/><metadata key="weight" value="2"/></plate></config>',
      },
      { name: "Metadata/plate_3.gcode", content: "G1 X1" },
      {
        name: "Metadata/model_settings.config",
        content:
          '<config><metadata key="plater_id" value="3"/><metadata key="plater_name" value="Engineering Plate"/></config>',
      },
    ]);

    const metadata = await parseArtifactMetadata(file);
    expect(metadata?.default_plate_id).toBe(3);
    expect(metadata?.plates.map((plate) => plate.plate_id)).toEqual([3, 5, 7, 9]);
    expect(metadata?.plates[0].name).toBe("Engineering Plate");
    expect(metadata?.plates[2].objects).toEqual(["json_obj"]);
    expect(metadata?.plates[3].has_thumbnail).toBe(true);
  });

  it("ignores traversal/unknown members and emits warning on oversized metadata files", async () => {
    const huge = "x".repeat(1024 * 1024 + 1);
    const file = build3mfFile("part.3mf", [
      { name: "Metadata/../plate_1.gcode", content: "" },
      { name: "Metadata/custom.xml", content: "<x/>" },
      { name: "Metadata/plate_2.png", content: "" },
      { name: "Metadata/plate_2.json", content: huge },
    ]);

    const metadata = await parseArtifactMetadata(file);
    expect(metadata?.default_plate_id).toBe(2);
    expect(metadata?.plates[0].has_thumbnail).toBe(true);
    expect(metadata?.warnings).toEqual(["metadata_file_too_large"]);
  });
});
