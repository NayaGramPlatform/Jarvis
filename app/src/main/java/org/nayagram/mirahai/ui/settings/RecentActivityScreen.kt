package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.tools.ToolDispatcher
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Read-only view of the dispatcher's bounded, in-memory tool audit log. */
@Composable
fun RecentActivityScreen(
    loadEntries: () -> List<ToolDispatcher.AuditEntry>,
    onBack: () -> Unit
) {
    val owner = LocalLifecycleOwner.current
    var entries by remember { mutableStateOf(loadEntries().asReversed()) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) entries = loadEntries().asReversed()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val palette = LocalJarvisPalette.current
    val formatter = remember { SimpleDateFormat("dd MMM, HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize().background(palette.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "recent activity", backLabel = "back", onBack = onBack)
        Spacer(Modifier.height(12.dp))
        Text("Recent tool calls recorded on this device. The log is temporary and is cleared when the app process is restarted.",
            style = JarvisTypography.bodyLight.copy(fontSize = 12.sp), color = palette.secondary)
        Spacer(Modifier.height(16.dp))
        if (entries.isEmpty()) {
            Text("No tool activity recorded yet.", style = JarvisTypography.bodyLight, color = palette.primary)
        } else {
            entries.forEach { entry ->
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.tool.replace('_', ' '), style = JarvisTypography.bodyLight, color = palette.primary)
                        Text(entry.status, style = JarvisTypography.statusMono.copy(fontSize = 10.sp),
                            color = if (entry.ok && entry.status != "verification required") palette.accent else palette.secondary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(formatter.format(Date(entry.timestampMs)), style = JarvisTypography.statusMono.copy(fontSize = 10.sp),
                        color = palette.secondary)
                    Text("This records the tool response only; it does not independently verify the requested outcome.",
                        style = JarvisTypography.bodyLight.copy(fontSize = 10.sp), color = palette.secondary)
                    Spacer(Modifier.height(8.dp))
                    HairlineDivider()
                }
            }
        }
    }
}
