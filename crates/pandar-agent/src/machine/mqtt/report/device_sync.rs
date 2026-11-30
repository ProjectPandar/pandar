use pandar_core::device_sync::{BambuDeviceSync, BambuExtruder, BambuNozzleDiameter};
use serde::Deserialize;

#[derive(Debug, Deserialize)]
pub(super) struct DeviceSyncReport {
    print: Option<DeviceSyncPrint>,
}

#[derive(Debug, Deserialize)]
struct DeviceSyncPrint {
    printer_type: Option<String>,
    home_flag: Option<i64>,
    nozzle_diameter: Option<BambuNozzleDiameter>,
    nozzle_type: Option<String>,
    flag3: Option<i64>,
    device: Option<DeviceSyncDevice>,
}

#[derive(Debug, Deserialize)]
struct DeviceSyncDevice {
    extruder: Option<BambuExtruder>,
}

impl DeviceSyncReport {
    pub(super) fn into_observation(self) -> Option<BambuDeviceSync> {
        let print = self.print?;
        let fields = BambuDeviceSync {
            printer_type: print.printer_type,
            home_flag: print.home_flag,
            nozzle_diameter: print.nozzle_diameter,
            nozzle_type: print.nozzle_type,
            flag3: print.flag3,
            extruder: print.device.and_then(|device| device.extruder),
        };
        (fields != BambuDeviceSync::default()).then_some(fields)
    }
}
