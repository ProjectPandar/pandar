package zip.iptables.pandar.android.ui.jobs

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zip.iptables.pandar.android.domain.model.PrinterFamily
import zip.iptables.pandar.android.domain.model.Severity
import zip.iptables.pandar.android.ui.components.ColorSwatchDot
import zip.iptables.pandar.android.ui.components.PrimaryButton
import zip.iptables.pandar.android.ui.components.SectionSubheader
import zip.iptables.pandar.android.ui.components.StatusBanner
import zip.iptables.pandar.android.ui.components.TonalCard
import zip.iptables.pandar.android.ui.components.formatBytes
import zip.iptables.pandar.android.ui.components.formatDurationSeconds

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DispatchJobScreen(
    state: DispatchJobUiState,
    onBack: () -> Unit,
    onSelectPrinter: (String) -> Unit,
    onFilePicked: (filename: String, contentType: String, bytes: ByteArray) -> Unit,
    onSelectPlate: (Int) -> Unit,
    onSetUseAms: (Boolean) -> Unit,
    onSetTimelapse: (Boolean) -> Unit,
    onSetAutoBedLeveling: (Int) -> Unit,
    onMapFilament: (Int, AmsSlotOption) -> Unit,
    onSubmit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var readingFile by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                readingFile = true
                val picked = withContext(Dispatchers.IO) { readUriFile(context, uri) }
                readingFile = false
                if (picked != null) {
                    onFilePicked(picked.first, picked.second, picked.third)
                }
            }
        }
    }

    val selectedPlate = state.metadata?.plates?.firstOrNull { it.plateId == state.selectedPlateId }
    val isMoonraker = state.selectedPrinter?.family == PrinterFamily.Moonraker

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text("派发打印任务") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!state.error.isNullOrBlank()) {
                StatusBanner(message = state.error, severity = Severity.CRITICAL)
            }

            // 1. Printer selection
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "目标打印机")
                if (state.printers.isEmpty()) {
                    StatusBanner(message = "当前没有可用打印机。", severity = Severity.WARNING)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.printers.forEach { printer ->
                            FilterChip(
                                selected = state.selectedPrinterId == printer.id,
                                onClick = { onSelectPrinter(printer.id) },
                                label = { Text("${printer.name} (${printer.status})") },
                            )
                        }
                    }
                }
            }

            // 2. File upload card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionSubheader(title = "切片文件")
                TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.filename ?: "未选择文件",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (state.filename != null) {
                                    formatBytes(state.fileSizeBytes)
                                } else if (isMoonraker) {
                                    "Klipper / Moonraker 请选择 .gcode 文件"
                                } else {
                                    "支持 .3mf / .gcode.3mf / .gcode（最大 256 MB）"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = !readingFile && !state.submitting,
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(if (state.filename == null) "选择文件" else "更换")
                        }
                    }

                    if (readingFile || state.parsingMetadata) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                if (readingFile) "正在读取文件…" else "正在解析 3MF 元数据…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 3. Plate selector & metadata
            state.metadata?.let { meta ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionSubheader(title = "打印盘位与切片信息 (${meta.plateCount} 盘)")
                    TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        if (meta.plates.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                meta.plates.forEach { plate ->
                                    FilterChip(
                                        selected = state.selectedPlateId == plate.plateId,
                                        onClick = { onSelectPlate(plate.plateId) },
                                        label = { Text("盘 ${plate.plateId}: ${plate.name}") },
                                    )
                                }
                            }
                        }
                        selectedPlate?.let { plate ->
                            val stats = buildList {
                                formatDurationSeconds(plate.estimatedTimeSeconds)?.let { add("预计 $it") }
                                plate.filamentWeightGrams?.let { add("耗材 %.1fg".format(it)) }
                                if (plate.objectCount > 0) add("${plate.objectCount} 个模型")
                            }.joinToString(" · ")
                            if (stats.isNotEmpty()) {
                                Text(stats, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        meta.warnings.forEach { warning ->
                            StatusBanner(message = warning, severity = Severity.WARNING)
                        }
                    }
                }
            }

            // 4. AMS & Filament Mapping
            if (!isMoonraker) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionSubheader(title = "AMS 耗材映射")
                    TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("启用 AMS 自动供料", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "关闭时将使用外挂料盘打印",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = state.useAms, onCheckedChange = onSetUseAms)
                        }

                        if (state.useAms) {
                            val filaments = selectedPlate?.filaments.orEmpty()
                            val slots = state.availableAmsSlots
                            if (filaments.isNotEmpty() && slots.isNotEmpty()) {
                                filaments.forEachIndexed { index, filament ->
                                    val chosen = state.filamentMappings[index]
                                    var menuExpanded by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ColorSwatchDot(hexColor = filament.color, size = 14.dp)
                                        Text(
                                            text = buildString {
                                                append("耗材 #${index + 1}")
                                                filament.filamentType?.let { append(" · $it") }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box {
                                            OutlinedButton(
                                                onClick = { menuExpanded = true },
                                                shape = RoundedCornerShape(12.dp),
                                            ) {
                                                Text(
                                                    chosen?.label ?: "选择槽位",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = menuExpanded,
                                                onDismissRequest = { menuExpanded = false },
                                            ) {
                                                slots.forEach { slot ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                            ) {
                                                                ColorSwatchDot(hexColor = slot.color, size = 12.dp)
                                                                Text(slot.label)
                                                            }
                                                        },
                                                        onClick = {
                                                            menuExpanded = false
                                                            onMapFilament(index, slot)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Print options
            if (!isMoonraker) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionSubheader(title = "打印选项")
                    TonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("开启延时摄影", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = state.timelapse, onCheckedChange = onSetTimelapse)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "自动热床调平",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val modes = listOf(0 to "关闭", 1 to "自动", 2 to "始终")
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                modes.forEachIndexed { idx, (value, label) ->
                                    SegmentedButton(
                                        selected = state.autoBedLeveling == value,
                                        onClick = { onSetAutoBedLeveling(value) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.size(4.dp))
            PrimaryButton(
                text = if (state.submitting) "正在上传并下发…" else "确认派发任务",
                onClick = onSubmit,
                enabled = !state.submitting && !readingFile && state.selectedPrinter != null && state.filename != null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.size(16.dp))
        }
    }
}

private fun readUriFile(context: Context, uri: Uri): Triple<String, String, ByteArray>? {
    val resolver = context.contentResolver
    var displayName = "print_job.3mf"
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            }
        }
    }
    val mime = resolver.getType(uri) ?: when {
        displayName.lowercase().endsWith(".3mf") -> "model/3mf"
        displayName.lowercase().endsWith(".gcode") -> "text/x-gcode"
        else -> "application/octet-stream"
    }
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    return Triple(displayName, mime, bytes)
}
