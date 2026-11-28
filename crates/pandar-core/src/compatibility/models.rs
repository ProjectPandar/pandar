use crate::PrintCalibrationMode;

use super::{CalibrationOption, Capability, NozzleLayout, PrintOptionCapabilities};

pub(super) fn print_options_for_model(model: Option<&str>) -> PrintOptionCapabilities {
    let on_off = || CalibrationOption {
        modes: vec![PrintCalibrationMode::On, PrintCalibrationMode::Off],
        default_mode: PrintCalibrationMode::On,
    };
    let auto_on_off = |default_mode| CalibrationOption {
        modes: vec![
            PrintCalibrationMode::Auto,
            PrintCalibrationMode::On,
            PrintCalibrationMode::Off,
        ],
        default_mode,
    };
    match model {
        Some("X2D") => PrintOptionCapabilities {
            timelapse: true,
            bed_leveling: Some(auto_on_off(PrintCalibrationMode::Auto)),
            flow_calibration: Some(auto_on_off(PrintCalibrationMode::Auto)),
            nozzle_offset_calibration: Some(auto_on_off(PrintCalibrationMode::Off)),
        },
        Some("P2S" | "H2S" | "A2L") => PrintOptionCapabilities {
            timelapse: true,
            bed_leveling: Some(auto_on_off(PrintCalibrationMode::Auto)),
            flow_calibration: Some(auto_on_off(PrintCalibrationMode::Auto)),
            nozzle_offset_calibration: None,
        },
        Some("A1" | "A1_MINI" | "X1" | "X1C" | "X1E") => PrintOptionCapabilities {
            timelapse: true,
            bed_leveling: Some(on_off()),
            flow_calibration: Some(on_off()),
            nozzle_offset_calibration: None,
        },
        Some("P1P" | "P1S") => PrintOptionCapabilities {
            timelapse: true,
            bed_leveling: Some(on_off()),
            flow_calibration: None,
            nozzle_offset_calibration: None,
        },
        Some("H2C" | "H3C" | "H2D" | "H2D_PRO") => PrintOptionCapabilities {
            timelapse: true,
            bed_leveling: Some(auto_on_off(PrintCalibrationMode::Auto)),
            flow_calibration: Some(auto_on_off(PrintCalibrationMode::Auto)),
            nozzle_offset_calibration: Some(auto_on_off(PrintCalibrationMode::Auto)),
        },
        _ => PrintOptionCapabilities::unknown(),
    }
}

pub(super) fn dual_nozzle_capability(model: Option<&str>) -> Capability {
    match model {
        Some("X2D" | "H2C" | "H2D" | "H2D_PRO") => Capability::Supported,
        Some(
            "A1" | "A1_MINI" | "A2L" | "X1" | "X1C" | "X1E" | "P1P" | "P1S" | "P2S" | "H2S" | "H3C"
            | "KLIPPER",
        ) => Capability::Unsupported,
        _ => Capability::Unknown,
    }
}

pub(super) fn chamber_fan_capability(model: Option<&str>) -> Capability {
    match model {
        Some("A1" | "A1_MINI" | "A2L" | "P1P" | "KLIPPER") => Capability::Unsupported,
        Some(
            "X1" | "X1C" | "X1E" | "P1S" | "P2S" | "X2D" | "H2C" | "H3C" | "H2D" | "H2D_PRO"
            | "H2S",
        ) => Capability::Supported,
        _ => Capability::Unknown,
    }
}

pub(super) fn nozzle_layout(model: Option<&str>) -> NozzleLayout {
    match model {
        Some("X2D") => NozzleLayout::MainAuxiliary,
        Some("H2C" | "H2D" | "H2D_PRO") => NozzleLayout::LeftRight,
        Some(
            "A1" | "A1_MINI" | "A2L" | "X1" | "X1C" | "X1E" | "P1P" | "P1S" | "P2S" | "H2S" | "H3C",
        ) => NozzleLayout::Single,
        _ => NozzleLayout::Unknown,
    }
}

pub fn normalize_model(model: &str) -> Option<String> {
    let compact = model
        .trim()
        .to_ascii_uppercase()
        .replace([' ', '-', '_'], "");
    if compact.is_empty() {
        return None;
    }

    let compact = compact.strip_prefix("BAMBULAB").unwrap_or(&compact);
    let normalized = match compact {
        "N1" => "A1_MINI",
        "N2S" => "A1",
        "N7" => "P2S",
        "N6" => "X2D",
        "BLP001" => "X1C",
        "BLP002" => "X1",
        "C13" => "X1E",
        "C11" => "P1P",
        "C12" => "P1S",
        "N9" => "A2L",
        "O1C" | "O1C2" => "H2C",
        "N10" => "H3C",
        "O1D" => "H2D",
        "O1E" => "H2D_PRO",
        "O1S" => "H2S",
        "X1" | "3DPRINTERX1" => "X1",
        "X1E" => "X1E",
        "X1CARBON" | "3DPRINTERX1CARBON" => "X1C",
        "A1MINI" | "A1M" | "A1MIN" => "A1_MINI",
        "A1" => "A1",
        "P1P" | "P1S" | "A2L" | "H2C" | "H3C" | "H2D" | "H2S" => compact,
        "H2DPRO" => "H2D_PRO",
        "P2S" => "P2S",
        "X2D" => "X2D",
        other => other,
    };

    Some(normalized.to_owned())
}
