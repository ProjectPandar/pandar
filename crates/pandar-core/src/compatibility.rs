use serde::{Deserialize, Serialize};

use crate::{PrintCalibrationMode, PrinterFamily};

mod models;

pub use models::normalize_model;
use models::{
    chamber_fan_capability, dual_nozzle_capability, nozzle_layout, print_options_for_model,
};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Capability {
    Supported,
    Unsupported,
    Unknown,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum NozzleLayout {
    Single,
    MainAuxiliary,
    LeftRight,
    Unknown,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
pub struct CompatibilityFeatures {
    pub chamber_temperature: Capability,
    pub drying: Capability,
    pub dual_nozzle: Capability,
    pub flow_calibration: Capability,
    pub vibration_calibration: Capability,
    pub nozzle_offset_calibration: Capability,
    pub live_controls: Capability,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
pub struct CalibrationOption {
    pub modes: Vec<PrintCalibrationMode>,
    pub default_mode: PrintCalibrationMode,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
pub struct PrintOptionCapabilities {
    pub timelapse: bool,
    pub bed_leveling: Option<CalibrationOption>,
    pub flow_calibration: Option<CalibrationOption>,
    pub nozzle_offset_calibration: Option<CalibrationOption>,
}

impl PrintOptionCapabilities {
    fn unknown() -> Self {
        Self {
            timelapse: false,
            bed_leveling: None,
            flow_calibration: None,
            nozzle_offset_calibration: None,
        }
    }
}

impl CompatibilityFeatures {
    fn unknown() -> Self {
        Self {
            chamber_temperature: Capability::Unknown,
            drying: Capability::Unknown,
            dual_nozzle: Capability::Unknown,
            flow_calibration: Capability::Unknown,
            vibration_calibration: Capability::Unknown,
            nozzle_offset_calibration: Capability::Unknown,
            live_controls: Capability::Unknown,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
pub struct DiagnosticCompatibility {
    pub normalized_model: Option<String>,
    pub external_storage: Capability,
    pub ftps_tls_1_2_cap: bool,
    pub features: CompatibilityFeatures,
    pub print_options: PrintOptionCapabilities,
    pub chamber_fan: Capability,
    pub nozzle_layout: NozzleLayout,
}

pub fn compatibility_for_printer(
    family: PrinterFamily,
    model: Option<&str>,
) -> DiagnosticCompatibility {
    match family {
        PrinterFamily::BambuLab => compatibility_for_model(model),
        PrinterFamily::Moonraker => {
            let normalized_model = model.and_then(normalize_model);
            DiagnosticCompatibility {
                normalized_model,
                external_storage: Capability::Unknown,
                ftps_tls_1_2_cap: false,
                features: CompatibilityFeatures {
                    chamber_temperature: Capability::Unsupported,
                    drying: Capability::Unsupported,
                    dual_nozzle: Capability::Unsupported,
                    flow_calibration: Capability::Unsupported,
                    vibration_calibration: Capability::Unsupported,
                    nozzle_offset_calibration: Capability::Unsupported,
                    live_controls: Capability::Supported,
                },
                print_options: PrintOptionCapabilities::unknown(),
                chamber_fan: Capability::Unsupported,
                nozzle_layout: NozzleLayout::Unknown,
            }
        }
    }
}

pub fn compatibility_for_model(model: Option<&str>) -> DiagnosticCompatibility {
    let normalized_model = model.and_then(normalize_model);
    let Some(key) = normalized_model.as_deref() else {
        return diagnostic(
            None,
            Capability::Unknown,
            false,
            CompatibilityFeatures::unknown(),
        );
    };
    let key = key.to_owned();

    match key.as_str() {
        "A1" | "A1_MINI" => diagnostic(
            normalized_model,
            Capability::Unsupported,
            false,
            CompatibilityFeatures {
                chamber_temperature: Capability::Unknown,
                drying: Capability::Unknown,
                dual_nozzle: Capability::Unsupported,
                flow_calibration: Capability::Supported,
                vibration_calibration: Capability::Unknown,
                nozzle_offset_calibration: Capability::Unknown,
                live_controls: Capability::Supported,
            },
        ),
        "X1C" | "A2L" => diagnostic(
            normalized_model,
            Capability::Unknown,
            false,
            CompatibilityFeatures {
                flow_calibration: Capability::Supported,
                live_controls: Capability::Supported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        "X1" | "X1E" => diagnostic(
            normalized_model,
            Capability::Unknown,
            false,
            CompatibilityFeatures {
                flow_calibration: Capability::Supported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        "P1S" => diagnostic(
            normalized_model,
            Capability::Unknown,
            false,
            CompatibilityFeatures {
                flow_calibration: Capability::Unsupported,
                live_controls: Capability::Supported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        "P1P" => diagnostic(
            normalized_model,
            Capability::Unknown,
            false,
            CompatibilityFeatures {
                flow_calibration: Capability::Unsupported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        "P2S" | "H2S" => diagnostic(
            normalized_model,
            Capability::Unknown,
            key == "P2S",
            CompatibilityFeatures {
                flow_calibration: Capability::Supported,
                nozzle_offset_calibration: Capability::Unsupported,
                live_controls: Capability::Supported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        "KLIPPER" => diagnostic(
            normalized_model,
            Capability::Unknown,
            false,
            CompatibilityFeatures {
                chamber_temperature: Capability::Unsupported,
                drying: Capability::Unsupported,
                flow_calibration: Capability::Unsupported,
                vibration_calibration: Capability::Unsupported,
                nozzle_offset_calibration: Capability::Unsupported,
                live_controls: Capability::Supported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        "X2D" | "H2C" | "H3C" | "H2D" | "H2D_PRO" => diagnostic(
            normalized_model,
            Capability::Unknown,
            key == "X2D",
            CompatibilityFeatures {
                flow_calibration: Capability::Supported,
                nozzle_offset_calibration: Capability::Supported,
                live_controls: Capability::Supported,
                ..CompatibilityFeatures::unknown()
            },
        ),
        _ => diagnostic(
            normalized_model,
            Capability::Unknown,
            false,
            CompatibilityFeatures::unknown(),
        ),
    }
}

fn diagnostic(
    normalized_model: Option<String>,
    external_storage: Capability,
    ftps_tls_1_2_cap: bool,
    mut features: CompatibilityFeatures,
) -> DiagnosticCompatibility {
    features.dual_nozzle = dual_nozzle_capability(normalized_model.as_deref());
    DiagnosticCompatibility {
        print_options: print_options_for_model(normalized_model.as_deref()),
        chamber_fan: chamber_fan_capability(normalized_model.as_deref()),
        nozzle_layout: nozzle_layout(normalized_model.as_deref()),
        normalized_model,
        external_storage,
        ftps_tls_1_2_cap,
        features,
    }
}

pub fn flow_calibration_supported(model: Option<&str>) -> bool {
    compatibility_for_model(model).features.flow_calibration == Capability::Supported
}

pub fn auto_flow_calibration_supported(model: Option<&str>) -> bool {
    matches!(
        model.and_then(normalize_model).as_deref(),
        Some("P2S" | "X2D" | "A2L" | "H2C" | "H3C" | "H2D" | "H2D_PRO" | "H2S")
    )
}

pub fn auto_bed_leveling_supported(model: Option<&str>) -> bool {
    matches!(
        model.and_then(normalize_model).as_deref(),
        Some("P2S" | "X2D" | "A2L" | "H2C" | "H3C" | "H2D" | "H2D_PRO" | "H2S")
    )
}

pub fn nozzle_offset_calibration_supported(model: Option<&str>) -> bool {
    compatibility_for_model(model)
        .features
        .nozzle_offset_calibration
        == Capability::Supported
}

pub fn live_controls_supported(model: Option<&str>) -> bool {
    compatibility_for_model(model).features.live_controls == Capability::Supported
}

pub fn live_controls_supported_for_printer(family: PrinterFamily, model: Option<&str>) -> bool {
    compatibility_for_printer(family, model)
        .features
        .live_controls
        == Capability::Supported
}

pub fn ftps_tls_1_2_cap(model: Option<&str>) -> bool {
    compatibility_for_model(model).ftps_tls_1_2_cap
}

/// Hotend positions of a nozzle-rack printer's rack (Studio DevNozzleRack):
/// six on the H2C's A/B rack, one per AMS 3H slot on the H3C's direct rack.
pub fn nozzle_rack_slot_count(model: Option<&str>) -> Option<u32> {
    match model.and_then(normalize_model).as_deref() {
        Some("H2C") => Some(6),
        Some("H3C") => Some(9),
        _ => None,
    }
}

pub fn studio_local_camera_supported(model: Option<&str>) -> bool {
    matches!(
        model.and_then(normalize_model).as_deref(),
        Some("A1" | "A1_MINI" | "P1S" | "A2L")
    )
}

#[cfg(test)]
mod tests;
