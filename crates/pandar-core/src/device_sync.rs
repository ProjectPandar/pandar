use serde::{Deserialize, Serialize};
use serde_json::Number;

#[derive(Debug, Default, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct BambuDeviceSync {
    pub printer_type: Option<String>,
    pub home_flag: Option<i64>,
    pub nozzle_diameter: Option<BambuNozzleDiameter>,
    pub nozzle_type: Option<String>,
    pub flag3: Option<i64>,
    pub extruder: Option<BambuExtruder>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(untagged)]
pub enum BambuNozzleDiameter {
    Number(Number),
    Text(String),
}

#[derive(Debug, Default, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct BambuExtruder {
    pub state: Option<i64>,
    pub info: Option<Vec<BambuExtruderInfo>>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct BambuExtruderInfo {
    pub id: Option<i64>,
    pub hnow: Option<i64>,
    pub snow: Option<i64>,
    pub stat: Option<i64>,
    pub info: Option<i64>,
}

#[derive(Debug, Default, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct BambuFilamentSwitch {
    #[serde(rename = "in")]
    pub input: Option<i64>,
    pub out: Option<i64>,
    pub stat: Option<i64>,
    pub info: Option<i64>,
}

impl BambuFilamentSwitch {
    pub fn merge(self, patch: Self) -> Self {
        Self {
            input: patch.input.or(self.input),
            out: patch.out.or(self.out),
            stat: patch.stat.or(self.stat),
            info: patch.info.or(self.info),
        }
    }
}
