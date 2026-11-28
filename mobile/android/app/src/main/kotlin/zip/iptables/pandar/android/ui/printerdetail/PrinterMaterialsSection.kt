package zip.iptables.pandar.android.ui.printerdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import zip.iptables.pandar.android.domain.model.AmsTray
import zip.iptables.pandar.android.domain.model.AmsUnit
import zip.iptables.pandar.android.domain.model.Printer
import zip.iptables.pandar.android.domain.model.PrinterControlIntent
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.ui.components.ColorSwatchDot
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.TonalCard

@Composable
internal fun MaterialsSection(
    printer: Printer,
    inFlight: Boolean,
    onRefreshMaterials: () -> Unit,
    onAmsLoad: (PrinterControlIntent.AmsLoadFilament) -> Unit,
    onAmsUnload: (PrinterControlIntent.AmsUnloadFilament) -> Unit,
    onAmsReread: (Int, Int) -> Unit,
) {
    val materials = printer.materials
    val isMoonraker = printer.family == PrinterFamily.Moonraker
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionSubheader(
            title = if (isMoonraker) "耗材通道（Filament Channels）" else "AMS 与耗材槽",
            trailing = {
                TextButton(
                    onClick = onRefreshMaterials,
                    enabled = !inFlight,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" 刷新")
                }
            },
        )

        if (materials == null || (materials.amsUnits.isEmpty() && materials.externalSpools.isEmpty())) {
            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text(
                    "暂未上报耗材槽数据，点击右上角刷新尝试同步。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return
        }

        val activeGlobal = materials.activeTray?.globalTrayId
        val activeAms = materials.activeTray?.amsId
        val activeSlot = materials.activeTray?.trayId

        materials.amsUnits.forEach { unit ->
            AmsUnitCard(
                unit = unit,
                isMoonraker = isMoonraker,
                activeGlobal = activeGlobal,
                activeAms = activeAms,
                activeSlot = activeSlot,
                enabled = !inFlight,
                onLoad = onAmsLoad,
                onUnload = onAmsUnload,
                onReread = onAmsReread,
            )
        }

        if (materials.externalSpools.isNotEmpty()) {
            TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text("外挂料盘", style = MaterialTheme.typography.titleSmall)
                materials.externalSpools.forEach { spool ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ColorSwatchDot(hexColor = spool.color, size = 16.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                spool.name ?: spool.type ?: "外挂料盘 ${spool.externalId ?: ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                listOfNotNull(
                                    spool.type,
                                    spool.remainingEstimate?.let { "余量 $it" },
                                ).joinToString(" · ").ifBlank { "已配置" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmsUnitCard(
    unit: AmsUnit,
    isMoonraker: Boolean,
    activeGlobal: Int?,
    activeAms: String?,
    activeSlot: String?,
    enabled: Boolean,
    onLoad: (PrinterControlIntent.AmsLoadFilament) -> Unit,
    onUnload: (PrinterControlIntent.AmsUnloadFilament) -> Unit,
    onReread: (Int, Int) -> Unit,
) {
    val amsIntId = unit.unitId?.toIntOrNull()
    TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = buildString {
                    append(if (isMoonraker) "通道组" else "AMS")
                    unit.unitId?.let { append(" #$it") }
                    unit.toolhead?.let { append(" · $it") }
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                unit.humidity?.let { hum ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.Default.WaterDrop,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(hum, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                unit.temperatureCelsius?.let { temp ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            Icons.Default.Air,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("${temp}°C", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        unit.trays.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { tray ->
                    val isActive = (activeGlobal != null && tray.globalTrayId == activeGlobal) ||
                        (activeAms != null && activeAms == unit.unitId && activeSlot == tray.trayId)
                    AmsTrayTile(
                        tray = tray,
                        amsId = amsIntId,
                        isActive = isActive,
                        isMoonraker = isMoonraker,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        onLoad = onLoad,
                        onUnload = onUnload,
                        onReread = onReread,
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AmsTrayTile(
    tray: AmsTray,
    amsId: Int?,
    isActive: Boolean,
    isMoonraker: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onLoad: (PrinterControlIntent.AmsLoadFilament) -> Unit,
    onUnload: (PrinterControlIntent.AmsUnloadFilament) -> Unit,
    onReread: (Int, Int) -> Unit,
) {
    val slotInt = tray.trayId?.toIntOrNull()
    val empty = tray.exists == false || (tray.type.isNullOrBlank() && tray.name.isNullOrBlank())
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ColorSwatchDot(hexColor = tray.color, size = 14.dp)
                Text(
                    text = if (empty) "空槽 #${tray.trayId ?: "-"}" else (tray.type ?: tray.name ?: "耗材"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = buildList {
                    if (isActive) add("使用中")
                    tray.remainingEstimate?.let { add(it) }
                    if (isEmpty()) add("槽位 ${tray.trayId ?: "-"}")
                }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isMoonraker && !empty && amsId != null && slotInt != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isActive) {
                        TextButton(
                            onClick = {
                                onUnload(
                                    PrinterControlIntent.AmsUnloadFilament(
                                        amsId = amsId,
                                        slotId = slotInt,
                                        globalTrayId = tray.globalTrayId,
                                    ),
                                )
                            },
                            enabled = enabled,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        ) { Text("退料", style = MaterialTheme.typography.labelSmall) }
                    } else {
                        TextButton(
                            onClick = {
                                onLoad(
                                    PrinterControlIntent.AmsLoadFilament(
                                        amsId = amsId,
                                        slotId = slotInt,
                                        globalTrayId = tray.globalTrayId,
                                    ),
                                )
                            },
                            enabled = enabled,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        ) { Text("进料", style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(
                        onClick = { onReread(amsId, slotInt) },
                        enabled = enabled,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) { Text("重读", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
    }
}
