use pandar_core::{
    BambuNozzleDevice, BambuNozzleHolder, BambuNozzleInfo, BambuNozzleSystem, PrinterCamera,
    PrinterCoolingFan, PrinterCoolingFanKind, PrinterCoolingMode, PrinterCoolingSystem,
    StudioFiniteF64, valid_physical_nozzle_id,
};
use tonic::Status;

pub(super) fn proto_cameras(
    cameras: Vec<pandar_protocol::agent::v1::PrinterCamera>,
) -> Result<Vec<PrinterCamera>, Status> {
    let mut parsed = Vec::with_capacity(cameras.len());
    for camera in cameras {
        let id = required(&camera.id, "camera id must not be blank")?;
        if parsed
            .iter()
            .any(|existing: &PrinterCamera| existing.id == id)
        {
            return Err(Status::invalid_argument("duplicate camera id"));
        }
        let name = trim_optional(camera.name).unwrap_or_else(|| id.clone());
        parsed.push(PrinterCamera {
            id,
            name,
            aspect_ratio: trim_optional(camera.aspect_ratio),
            touch_supported: camera.touch_supported,
        });
    }
    Ok(parsed)
}

pub(super) fn proto_cooling_system(
    system: pandar_protocol::agent::v1::PrinterCoolingSystem,
) -> Result<PrinterCoolingSystem, Status> {
    use pandar_protocol::agent::v1::{
        PrinterCoolingFanKind as ProtoFanKind, PrinterCoolingMode as ProtoMode,
    };

    let mode = system
        .mode
        .map(|mode| {
            ProtoMode::try_from(mode)
                .map_err(|_| Status::invalid_argument("invalid cooling system mode"))
                .and_then(|mode| match mode {
                    ProtoMode::Cooling => Ok(PrinterCoolingMode::Cooling),
                    ProtoMode::Heating => Ok(PrinterCoolingMode::Heating),
                    ProtoMode::Exhaust => Ok(PrinterCoolingMode::Exhaust),
                    ProtoMode::FullCooling => Ok(PrinterCoolingMode::FullCooling),
                    ProtoMode::Unspecified => {
                        Err(Status::invalid_argument("invalid cooling system mode"))
                    }
                })
        })
        .transpose()?;
    let mut fans = Vec::with_capacity(system.fans.len());
    for fan in system.fans {
        let kind = match ProtoFanKind::try_from(fan.kind)
            .map_err(|_| Status::invalid_argument("invalid cooling fan kind"))?
        {
            ProtoFanKind::Hotend => PrinterCoolingFanKind::Hotend,
            ProtoFanKind::PartCooling => PrinterCoolingFanKind::PartCooling,
            ProtoFanKind::Auxiliary => PrinterCoolingFanKind::Auxiliary,
            ProtoFanKind::Chamber => PrinterCoolingFanKind::Chamber,
            ProtoFanKind::HotendSecond => PrinterCoolingFanKind::HotendSecond,
            ProtoFanKind::Controller => PrinterCoolingFanKind::Controller,
            ProtoFanKind::InnerLoop => PrinterCoolingFanKind::InnerLoop,
            ProtoFanKind::AuxiliarySecond => PrinterCoolingFanKind::AuxiliarySecond,
            ProtoFanKind::Unspecified => {
                return Err(Status::invalid_argument("invalid cooling fan kind"));
            }
        };
        if fan.speed_percent > 100
            || fans
                .iter()
                .any(|value: &PrinterCoolingFan| value.kind == kind)
        {
            return Err(Status::invalid_argument("invalid cooling fan entry"));
        }
        fans.push(PrinterCoolingFan {
            kind,
            speed_percent: fan.speed_percent as u8,
        });
    }
    fans.sort_by_key(|fan| fan.kind);
    if mode.is_none() && fans.is_empty() {
        return Err(Status::invalid_argument("cooling system is empty"));
    }
    Ok(PrinterCoolingSystem { mode, fans })
}

pub(super) fn proto_nozzle_system(
    system: pandar_protocol::agent::v1::PrinterNozzleSystem,
) -> Result<BambuNozzleSystem, Status> {
    let nozzle = system
        .nozzle
        .ok_or_else(|| Status::invalid_argument("nozzle system requires nozzle data"))?;
    if nozzle.info.is_empty() {
        return Err(Status::invalid_argument(
            "nozzle system requires at least one nozzle",
        ));
    }
    let mut info = Vec::with_capacity(nozzle.info.len());
    for value in nozzle.info {
        if !valid_physical_nozzle_id(value.id)
            || info
                .iter()
                .any(|existing: &BambuNozzleInfo| existing.id == value.id)
            || !value.diameter.is_finite()
            || !(0.0..=0.8).contains(&value.diameter)
            || value.nozzle_type.trim().is_empty()
            || value.nozzle_type.len() > 32
            || value
                .wear
                .is_some_and(|wear| !wear.is_finite() || wear < 0.0)
        {
            return Err(Status::invalid_argument("invalid nozzle system entry"));
        }
        info.push(BambuNozzleInfo {
            id: value.id,
            diameter: StudioFiniteF64::try_from(f64::from(value.diameter))
                .map_err(|_| Status::invalid_argument("invalid nozzle diameter"))?,
            nozzle_type: value.nozzle_type,
            stat: value.stat,
            fila_id: value.fila_id,
            wear: value
                .wear
                .map(|wear| StudioFiniteF64::try_from(f64::from(wear)))
                .transpose()
                .map_err(|_| Status::invalid_argument("invalid nozzle wear"))?,
            p_t: value.print_time,
            color_m: value.color,
            addr_id: value.addr_id,
        });
    }
    info.sort_by_key(|value| value.id);
    Ok(BambuNozzleSystem {
        nozzle: BambuNozzleDevice {
            exist: nozzle.exist,
            state: nozzle.state,
            src_id: nozzle
                .src_id
                .filter(|value| valid_physical_nozzle_id(*value)),
            tar_id: nozzle
                .tar_id
                .filter(|value| valid_physical_nozzle_id(*value)),
            info,
        },
        holder: system.holder.map(|holder| BambuNozzleHolder {
            stat: holder.stat.filter(|value| (-1..=9).contains(value)),
            pos: holder.pos.filter(|value| (0..=3).contains(value)),
            info: holder.info.filter(|value| (-1..=1).contains(value)),
        }),
    })
}

pub(super) fn required(value: &str, message: &'static str) -> Result<String, Status> {
    let value = value.trim();
    if value.is_empty() {
        return Err(Status::invalid_argument(message));
    }

    Ok(value.to_string())
}

pub(super) fn trim_optional(value: String) -> Option<String> {
    let value = value.trim();
    (!value.is_empty()).then(|| value.to_string())
}
