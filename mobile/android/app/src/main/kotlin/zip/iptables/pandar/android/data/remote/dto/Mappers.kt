package zip.iptables.pandar.android.data.remote.dto

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import zip.iptables.pandar.android.domain.model.ActiveTray
import zip.iptables.pandar.android.domain.model.Agent
import zip.iptables.pandar.android.domain.model.AgentPairingBundle
import zip.iptables.pandar.android.domain.model.AmsTray
import zip.iptables.pandar.android.domain.model.AmsUnit
import zip.iptables.pandar.android.domain.model.ArtifactFilament
import zip.iptables.pandar.android.domain.model.ArtifactMetadata
import zip.iptables.pandar.android.domain.model.ArtifactPlate
import zip.iptables.pandar.android.domain.model.AuditEvent
import zip.iptables.pandar.android.domain.model.CameraTouchAction
import zip.iptables.pandar.android.domain.model.ClearJobsOutcome
import zip.iptables.pandar.android.domain.model.Command
import zip.iptables.pandar.android.domain.model.CoolingFan
import zip.iptables.pandar.android.domain.model.CoolingSystem
import zip.iptables.pandar.android.domain.model.CreatedJoinLink
import zip.iptables.pandar.android.domain.model.CreatedTenantToken
import zip.iptables.pandar.android.domain.model.ExternalSpool
import zip.iptables.pandar.android.domain.model.HmsItem
import zip.iptables.pandar.android.domain.model.Job
import zip.iptables.pandar.android.domain.model.JobArtifact
import zip.iptables.pandar.android.domain.model.JobPrint
import zip.iptables.pandar.android.domain.model.JoinLink
import zip.iptables.pandar.android.domain.model.Materials
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterCamera
import zip.iptables.pandar.android.domain.model.PrinterCompatibility
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.PrinterNozzleTemp
import zip.iptables.pandar.android.domain.model.PrinterPrint
import zip.iptables.pandar.android.domain.model.TenantToken
import zip.iptables.pandar.android.domain.model.TenantUser
import zip.iptables.pandar.android.domain.model.WhoamiProfile
import zip.iptables.pandar.android.domain.model.WhoamiUser

fun PrinterDto.toDomain(): Printer = Printer(
    id = id,
    tenantId = tenantId,
    agentId = agentId,
    serialNumber = serialNumber,
    family = when (printerFamily) {
        PrinterFamilyDto.BAMBU_LAB -> PrinterFamily.BambuLab
        PrinterFamilyDto.MOONRAKER -> PrinterFamily.Moonraker
    },
    name = name,
    model = model,
    status = status,
    lastSeenAt = lastSeenAt,
    createdAt = createdAt,
    nozzleTemperatures = nozzleTemperatures.orEmpty().map { it.toDomain() },
    activeNozzle = activeNozzle,
    bedTemperatureCelsius = bedTemperatureCelsius,
    bedTargetTemperatureCelsius = bedTargetTemperatureCelsius,
    chamberTemperatureCelsius = chamberTemperatureCelsius,
    chamberTargetTemperatureCelsius = chamberTargetTemperatureCelsius,
    chamberLightOn = chamberLightOn,
    coolingSystem = coolingSystem?.toDomain(),
    cameras = cameras.orEmpty().map { it.toDomain() },
    compatibility = compatibility.toDomain(),
    print = print?.toDomain(),
    materials = materials?.toDomain(),
)

fun PrinterCameraDto.toDomain(): PrinterCamera = PrinterCamera(
    id = id,
    name = name,
    aspectRatio = aspectRatio,
    touchSupported = touchSupported,
)

fun CameraTouchAction.toDto(): CameraTouchActionDto = when (this) {
    CameraTouchAction.Down -> CameraTouchActionDto.DOWN
    CameraTouchAction.Move -> CameraTouchActionDto.MOVE
    CameraTouchAction.Up -> CameraTouchActionDto.UP
}

private fun PrinterNozzleTempDto.toDomain(): PrinterNozzleTemp =
    PrinterNozzleTemp(label, currentCelsius, targetCelsius, diameterMm, nozzleType)

private fun CoolingSystemDto.toDomain(): CoolingSystem = CoolingSystem(
    mode = mode?.wireValue,
    fans = fans.map { CoolingFan(it.kind.wireValue, it.speedPercent) },
)

private fun PrinterCompatibilityDto.toDomain(): PrinterCompatibility = PrinterCompatibility(
    normalizedModel = normalizedModel,
    externalStorage = externalStorage.wireValue,
    ftpsTls12Cap = ftpsTls_1_2Cap,
    chamberFan = chamberFan.wireValue,
    nozzleLayout = nozzleLayout.wireValue,
    chamberTemperature = features.chamberTemperature.wireValue,
    dualNozzle = features.dualNozzle.wireValue,
    liveControls = features.liveControls.wireValue,
    timelapseSupported = printOptions.timelapse,
    bedLevelingModes = printOptions.bedLeveling?.modes.orEmpty(),
    bedLevelingDefault = printOptions.bedLeveling?.defaultMode,
)

private fun PrinterPrintDto.toDomain(): PrinterPrint = PrinterPrint(
    gcodeState = gcodeState,
    subtaskName = subtaskName,
    gcodeFile = gcodeFile,
    progressPercent = progressPercent,
    speedLevel = speedLevel,
    remainingTimeMinutes = remainingTimeMinutes,
    currentLayer = currentLayer,
    totalLayers = totalLayers,
    printError = printError,
    hms = hms.map { HmsItem(it.attr, it.code) },
)

fun AgentDto.toDomain(): Agent = Agent(id, tenantId, name, status, createdAt)

fun CommandResponseDto.toDomain(): Command = Command(
    id,
    tenantId,
    agentId,
    printerId,
    kind,
    status.wireValue,
    payloadJson,
    error,
    resultJson,
    createdAt,
    updatedAt,
)

fun ArtifactMetadataDto.toDomain(): ArtifactMetadata = ArtifactMetadata(
    displayName = displayName,
    defaultPlateId = defaultPlateId,
    plateCount = plateCount,
    plates = plates.map { plate ->
        ArtifactPlate(
            plateId = plate.plateId,
            name = plate.name,
            estimatedTimeSeconds = plate.estimatedTimeSeconds,
            filamentWeightGrams = plate.filamentWeightGrams,
            objectCount = plate.objectCount,
            objects = plate.objects,
            filaments = plate.filaments.map { filament ->
                ArtifactFilament(
                    filamentId = filament.filamentId,
                    trayInfoIdx = filament.trayInfoIdx,
                    nozzleId = filament.nozzleId,
                    filamentType = filament.filamentType,
                    color = filament.color,
                    usedGrams = filament.usedGrams,
                )
            },
        )
    },
    warnings = warnings,
)

fun JobDto.toDomain(): Job = Job(
    id = id,
    printerId = printerId,
    agentId = agentId,
    artifactId = artifactId,
    commandId = commandId,
    status = status.wireValue,
    error = error,
    createdAt = createdAt,
    updatedAt = updatedAt,
    print = JobPrint(
        print.status.wireValue,
        print.progressPercent,
        print.remainingTimeMinutes,
        print.currentLayer,
        print.totalLayers,
        print.activeFile,
        print.error,
        print.startedAt,
        print.finishedAt,
        print.updatedAt,
    ),
    artifact = JobArtifact(
        artifact.id,
        artifact.filename,
        artifact.contentType,
        artifact.sizeBytes,
        artifact.createdAt,
        artifact.metadata?.toDomain(),
    ),
    commandStatus = command.status.wireValue,
    materialSummary = material.filamentUsage.mapNotNull { usage ->
        val type = usage.filamentType ?: return@mapNotNull null
        val slot = when {
            usage.amsId != null && usage.trayId != null -> "AMS ${usage.amsId}-${usage.trayId}"
            usage.externalId != null -> "External ${usage.externalId}"
            else -> null
        }
        listOfNotNull(type, slot).joinToString(" · ")
    },
)

fun PrinterMaterialsDto.toDomain(): Materials = Materials(
    amsUnits = amsUnits.map { unit ->
        AmsUnit(
            unitId = unit.unitId,
            unitKind = unit.unitKind,
            humidity = unit.humidity.flexibleString()
                ?: unit.humidityLevel.flexibleString(),
            temperatureCelsius = unit.temperatureCelsius.flexibleString(),
            toolhead = unit.toolhead,
            trays = unit.trays.orEmpty().map { tray ->
                AmsTray(
                    trayId = tray.trayId,
                    type = tray.type,
                    color = tray.color,
                    name = tray.name,
                    remainingEstimate = tray.remainingEstimate.flexibleString(),
                    kValue = tray.kValue.flexibleString(),
                    globalTrayId = tray.globalTrayId,
                    exists = tray.exists,
                )
            },
        )
    },
    externalSpools = externalSpools.map { spool ->
        ExternalSpool(
            externalId = spool.externalId,
            trayId = spool.trayId,
            type = spool.type,
            color = spool.color,
            name = spool.name,
            remainingEstimate = spool.remainingEstimate.flexibleString(),
            kValue = spool.kValue.flexibleString(),
            globalTrayId = spool.globalTrayId,
            exists = spool.exists,
        )
    },
    activeTray = activeTray?.let {
        ActiveTray(
            kind = it.kind,
            amsId = it.amsId,
            trayId = it.trayId,
            globalTrayId = it.globalTrayId,
            externalId = it.externalId,
        )
    },
    observedAt = observedAt,
)

fun WhoamiResponseDto.toDomain(): WhoamiProfile = WhoamiProfile(
    tokenId = tokenId,
    tokenName = tokenName,
    tenantId = tenantId,
    tenantSlug = tenantSlug,
    tenantDisplayName = tenantDisplayName,
    scopes = scopes,
    effectiveRole = effectiveRole,
    expiresAt = expiresAt,
    user = user?.let { WhoamiUser(it.id, it.email, it.displayName, it.role) },
)

fun UserListResponseDto.toDomain(): List<TenantUser> {
    val providersByUser = identities.groupBy({ it.userId }, { it.provider })
    return users.map { user ->
        TenantUser(
            id = user.id,
            email = user.email,
            displayName = user.displayName,
            role = user.role,
            providers = providersByUser[user.id].orEmpty().distinct(),
            createdAt = user.createdAt,
        )
    }
}

fun JoinLinkResponseDto.toDomain(): JoinLink = JoinLink(
    id = id,
    role = role,
    emailConstraint = emailConstraint,
    expiresAt = expiresAt,
    maxUses = maxUses,
    usedCount = usedCount,
    revokedAt = revokedAt,
    createdAt = createdAt,
)

fun JoinLinkWithPlaintextResponseDto.toDomain(): CreatedJoinLink = CreatedJoinLink(
    joinLink = joinLink.toDomain(),
    plaintextToken = token,
)

fun TenantTokenResponseDto.toDomain(): TenantToken = TenantToken(
    id = id,
    name = name,
    scopes = scopes,
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
    expiresAt = expiresAt,
    revokedAt = revokedAt,
)

fun TenantTokenWithPlaintextResponseDto.toDomain(): CreatedTenantToken = CreatedTenantToken(
    tenantToken = tenantToken.toDomain(),
    plaintextToken = token,
)

fun RotatedTenantTokenResponseDto.toDomain(): CreatedTenantToken = CreatedTenantToken(
    tenantToken = tenantToken.toDomain(),
    plaintextToken = token,
)

fun AuditEventResponseDto.toDomain(): AuditEvent = AuditEvent(
    id = id,
    actorType = actorType,
    userId = userId,
    action = action,
    targetType = targetType,
    targetId = targetId,
    createdAt = createdAt,
)

fun AgentPairingResponseDto.toDomain(): AgentPairingBundle = AgentPairingBundle(
    agent = agent.toDomain(),
    agentEnv = agentEnv,
)

fun ClearJobsOutcomeDto.toDomain(): ClearJobsOutcome = ClearJobsOutcome(
    deletedCount = deletedCount,
    retainedActiveCount = retainedActiveCount,
)

private fun JsonElement?.flexibleString(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
