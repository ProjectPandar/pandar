package zip.iptables.pandar.android.data.remote.dto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import zip.iptables.pandar.android.data.remote.appJson
import zip.iptables.pandar.android.domain.model.PrinterFamily

class PrinterListDtoTest {

    @Test fun rejects_printer_without_compatibility() {
        val json = """
        {"printers":[{
          "id":"p2","tenant_id":"t1","agent_id":"a1","serial_number":"SN002","printer_family":"bambu_lab",
          "name":"Bare","model":null,"status":"offline",
          "last_seen_at":"2026-07-05T10:00:00Z","created_at":"2026-01-01T00:00:00Z",
          "materials":null
        }]}
        """.trimIndent()

        assertThrows(kotlinx.serialization.MissingFieldException::class.java) {
            appJson.decodeFromString<PrinterListDto>(json)
        }
    }

    @Test fun parses_full_printer_with_materials() {
        val json = """
        {"printers":[{
          "id":"p1","tenant_id":"t1","agent_id":"a1","serial_number":"SN001","printer_family":"bambu_lab",
          "name":"Garage A2L","model":"A2L","compatibility":$UNKNOWN_PRINTER_COMPATIBILITY_JSON,"status":"running",
          "last_seen_at":"2026-07-05T10:00:00Z","created_at":"2026-01-01T00:00:00Z",
          "nozzle_temperatures":[
            {"label":"0","current_celsius":"220","target_celsius":"220"},
            {"label":"1","current_celsius":null,"target_celsius":null}
          ],
          "nozzle_system":{"nozzle":{"info":[
            {"id":0,"diameter":0.4,"type":"HS","wear":128.0},
            {"id":1,"diameter":0.4,"type":"HS","wear":128.5}
          ]}},
          "active_nozzle":"0",
          "bed_temperature_celsius":"60","bed_target_temperature_celsius":"60",
          "chamber_temperature_celsius":null,"chamber_light_on":true,
          "materials":{
            "ams_units":[{"unit_id":"0","unit_kind":"ams_lite_mixed","humidity":"2","trays":[
              {"tray_id":"0","type":"PLA","color":"#FFFFFF","name":"White","global_tray_id":24,"remaining_estimate":"100","exists":true}
            ]}],
            "external_spools":[{"external_id":"0","type":"PETG","color":"#000000","global_tray_id":4}],
            "active_tray":{"kind":"ams","global_tray_id":24},
            "observed_at":"2026-07-05T10:00:00Z"
          }
        }]}
        """.trimIndent()

        val dto = appJson.decodeFromString<PrinterListDto>(json)
        assertEquals(1, dto.printers.size)
        assertEquals(listOf(128.0, 128.5), dto.printers.single().nozzleSystem!!.nozzle.info.map { it.wear })
        val p = dto.printers[0].toDomain()
        assertEquals("Garage A2L", p.name)
        assertEquals("A2L", p.model)
        assertEquals("running", p.status)
        assertEquals(PrinterFamily.BambuLab, p.family)
        assertEquals(true, p.chamberLightOn)
        assertEquals(2, p.nozzleTemperatures.size)
        assertEquals("220", p.nozzleTemperatures[0].currentCelsius)
        assertNull(p.nozzleTemperatures[1].currentCelsius)
        assertNotNull(p.materials)
        val materials = p.materials!!
        assertEquals(1, materials.amsUnits.size)
        assertEquals("0", materials.amsUnits[0].unitId)
        assertEquals("ams_lite_mixed", materials.amsUnits[0].unitKind)
        assertEquals(1, materials.amsUnits[0].trays.size)
        val tray = materials.amsUnits[0].trays[0]
        assertEquals("PLA", tray.type)
        assertEquals("#FFFFFF", tray.color)
        assertEquals(24, tray.globalTrayId)
        assertEquals(1, materials.externalSpools.size)
        assertEquals("PETG", materials.externalSpools[0].type)
        assertEquals(4, materials.externalSpools[0].globalTrayId)
        assertEquals("ams", materials.activeTray?.kind)
        assertEquals(24, materials.activeTray?.globalTrayId)
    }

    @Test fun parses_dynamic_multi_cameras_with_touch_capability() {
        val json = """
        {"printers":[{
          "id":"p-u1","tenant_id":"t1","agent_id":"a1","serial_number":"U1-SN","printer_family":"moonraker",
          "name":"Index U1","model":"Snapmaker U1","compatibility":$UNKNOWN_PRINTER_COMPATIBILITY_JSON,"status":"idle",
          "last_seen_at":"2026-11-30T10:00:00Z","created_at":"2026-11-30T00:00:00Z",
          "chamber_light_on":true,
          "cameras":[
            {"id":"cam-case-uuid","name":"case","aspect_ratio":"16:9","touch_supported":false},
            {"id":"cam-gui-uuid","name":"gui","aspect_ratio":"480:320","touch_supported":true}
          ],
          "materials":null
        }]}
        """.trimIndent()

        val printer = appJson.decodeFromString<PrinterListDto>(json).printers.single().toDomain()
        assertEquals(2, printer.cameras.size)
        assertEquals("cam-case-uuid", printer.cameras[0].id)
        assertEquals("case", printer.cameras[0].name)
        assertEquals("16:9", printer.cameras[0].aspectRatio)
        assertEquals(false, printer.cameras[0].touchSupported)
        assertEquals("cam-gui-uuid", printer.cameras[1].id)
        assertEquals("gui", printer.cameras[1].name)
        assertEquals("480:320", printer.cameras[1].aspectRatio)
        assertEquals(true, printer.cameras[1].touchSupported)
    }
}
