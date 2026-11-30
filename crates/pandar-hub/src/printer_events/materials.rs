use std::collections::BTreeMap;

use pandar_core::device_sync::BambuFilamentSwitch;
use serde::{Deserialize, Serialize};
use serde_json::Number;

use crate::repositories::{MaterialJsonValue, MaterialSnapshot};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PrinterEventMaterials {
    pub ams_units: PrinterEventMaterialJson,
    pub external_spools: PrinterEventMaterialJson,
    pub active_tray: Option<PrinterEventMaterialJson>,
    pub filament_switch_installed: Option<bool>,
    pub filament_switch: Option<BambuFilamentSwitch>,
    pub cfg: Option<String>,
    pub aux: Option<String>,
    pub stat: Option<String>,
    pub observed_at: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(untagged)]
pub enum PrinterEventMaterialJson {
    Object(BTreeMap<String, PrinterEventMaterialJson>),
    Array(Vec<PrinterEventMaterialJson>),
    String(String),
    Number(Number),
    Bool(bool),
    Null,
}

impl From<MaterialSnapshot> for PrinterEventMaterials {
    fn from(snapshot: MaterialSnapshot) -> Self {
        let mut ams_units = scrub_material_json(snapshot.ams_units);
        if let PrinterEventMaterialJson::Array(units) = &mut ams_units {
            for unit in units {
                if let PrinterEventMaterialJson::Object(unit) = unit
                    && let Some(trays) = unit.get_mut("trays")
                {
                    trays.normalize_tray_metadata();
                }
            }
        }
        let mut external_spools = scrub_material_json(snapshot.external_spools);
        external_spools.normalize_tray_metadata();
        Self {
            ams_units,
            external_spools,
            active_tray: snapshot.active_tray.map(scrub_material_json),
            filament_switch_installed: snapshot.filament_switch_installed,
            filament_switch: snapshot.filament_switch,
            observed_at: snapshot.observed_at,
            cfg: snapshot.cfg,
            aux: snapshot.aux,
            stat: snapshot.stat,
        }
    }
}

fn scrub_material_json(value: MaterialJsonValue) -> PrinterEventMaterialJson {
    PrinterEventMaterialJson::from(value).scrubbed()
}

impl PrinterEventMaterialJson {
    fn normalize_tray_metadata(&mut self) {
        let Self::Array(trays) = self else { return };
        for tray in trays {
            let Self::Object(tray) = tray else { continue };
            let color_type = tray.entry("color_type".to_owned()).or_insert(Self::Null);
            if !matches!(color_type, Self::Number(number) if number.as_i64().is_some_and(|value| i32::try_from(value).is_ok()))
            {
                *color_type = Self::Null;
            }
            for key in ["vendor", "sub_type"] {
                let value = tray.entry(key.to_owned()).or_insert(Self::Null);
                if !matches!(value, Self::String(_)) {
                    *value = Self::Null;
                }
            }
        }
    }

    fn scrubbed(self) -> Self {
        match self {
            Self::Array(values) => Self::Array(values.into_iter().map(Self::scrubbed).collect()),
            Self::Object(map) => Self::Object(
                map.into_iter()
                    .filter_map(|(key, value)| {
                        (!credential_key(&key)).then(|| (key, value.scrubbed()))
                    })
                    .collect(),
            ),
            value => value,
        }
    }
}

impl From<MaterialJsonValue> for PrinterEventMaterialJson {
    fn from(value: MaterialJsonValue) -> Self {
        match value {
            MaterialJsonValue::Object(object) => Self::Object(
                object
                    .into_iter()
                    .map(|(key, value)| (key, Self::from(value)))
                    .collect(),
            ),
            MaterialJsonValue::Array(values) => {
                Self::Array(values.into_iter().map(Self::from).collect())
            }
            MaterialJsonValue::String(value) => Self::String(value),
            MaterialJsonValue::Number(value) => Self::Number(value),
            MaterialJsonValue::Bool(value) => Self::Bool(value),
            MaterialJsonValue::Null => Self::Null,
        }
    }
}

fn credential_key(key: &str) -> bool {
    let key = key.to_ascii_lowercase();
    ["access_code", "password", "passwd", "token", "auth"]
        .iter()
        .any(|needle| key.contains(needle))
}
