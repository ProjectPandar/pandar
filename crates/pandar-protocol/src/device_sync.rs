use pandar_core::device_sync as core;

use crate::agent::v1::{self, bambu_device_sync::NozzleDiameter};

pub fn proto_device_sync(sync: core::BambuDeviceSync) -> v1::BambuDeviceSync {
    v1::BambuDeviceSync {
        printer_type: sync.printer_type,
        home_flag: sync.home_flag,
        nozzle_diameter: sync.nozzle_diameter.map(|diameter| match diameter {
            core::BambuNozzleDiameter::Text(text) => NozzleDiameter::Text(text),
            core::BambuNozzleDiameter::Number(number) => NozzleDiameter::Number(number.to_string()),
        }),
        nozzle_type: sync.nozzle_type,
        flag3: sync.flag3,
        extruder: sync.extruder.map(|extruder| v1::BambuExtruder {
            state: extruder.state,
            info: extruder.info.map(|info| v1::BambuExtruderEntries {
                entries: info
                    .into_iter()
                    .map(|entry| v1::BambuExtruderInfo {
                        id: entry.id,
                        hnow: entry.hnow,
                        snow: entry.snow,
                        stat: entry.stat,
                        info: entry.info,
                    })
                    .collect(),
            }),
        }),
    }
}

pub fn core_device_sync(
    sync: v1::BambuDeviceSync,
) -> Result<core::BambuDeviceSync, serde_json::Error> {
    let diameter = match sync.nozzle_diameter {
        Some(NozzleDiameter::Text(text)) => Some(core::BambuNozzleDiameter::Text(text)),
        Some(NozzleDiameter::Number(number)) => {
            Some(core::BambuNozzleDiameter::Number(number.parse()?))
        }
        None => None,
    };
    Ok(core::BambuDeviceSync {
        printer_type: sync.printer_type,
        home_flag: sync.home_flag,
        nozzle_diameter: diameter,
        nozzle_type: sync.nozzle_type,
        flag3: sync.flag3,
        extruder: sync.extruder.map(|extruder| core::BambuExtruder {
            state: extruder.state,
            info: extruder.info.map(|info| {
                info.entries
                    .into_iter()
                    .map(|entry| core::BambuExtruderInfo {
                        id: entry.id,
                        hnow: entry.hnow,
                        snow: entry.snow,
                        stat: entry.stat,
                        info: entry.info,
                    })
                    .collect()
            }),
        }),
    })
}
