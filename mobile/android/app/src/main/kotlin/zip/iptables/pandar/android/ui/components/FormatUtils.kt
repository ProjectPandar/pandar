package zip.iptables.pandar.android.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun ColorSwatchDot(hexColor: String?, size: Dp = 14.dp, modifier: Modifier = Modifier) {
    val parsed = parseHexColor(hexColor) ?: MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(parsed)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), CircleShape),
    )
}

fun parseHexColor(raw: String?): Color? {
    val cleaned = raw?.trim()?.removePrefix("#")?.takeIf { it.isNotEmpty() } ?: return null
    val rgb = when (cleaned.length) {
        6 -> cleaned
        8 -> cleaned.substring(0, 6) // Bambu colors are RRGGBBAA
        else -> return null
    }
    return runCatching {
        Color(android.graphics.Color.parseColor("#$rgb"))
    }.getOrNull()
}

fun formatRemainingMinutes(minutes: Int?): String? {
    if (minutes == null || minutes < 0) return null
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

fun formatDurationSeconds(seconds: Int?): String? {
    if (seconds == null || seconds <= 0) return null
    return formatRemainingMinutes((seconds + 59) / 60)
}

fun formatBytes(sizeBytes: Long): String = when {
    sizeBytes >= 1024L * 1024L -> "%.1f MB".format(sizeBytes / (1024.0 * 1024.0))
    sizeBytes >= 1024L -> "%.1f KB".format(sizeBytes / 1024.0)
    else -> "$sizeBytes B"
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
