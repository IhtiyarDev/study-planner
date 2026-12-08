package dev.ihtiyar.tempo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ihtiyar.tempo.R
import dev.ihtiyar.tempo.ui.AppState
import dev.ihtiyar.tempo.ui.components.ButtonKind
import dev.ihtiyar.tempo.ui.components.Divider
import dev.ihtiyar.tempo.ui.components.SectionLabel
import dev.ihtiyar.tempo.ui.components.SettingRow
import dev.ihtiyar.tempo.ui.components.TempoButton
import dev.ihtiyar.tempo.ui.components.TempoCard
import dev.ihtiyar.tempo.ui.components.TempoDialog
import dev.ihtiyar.tempo.ui.theme.Tempo
import dev.ihtiyar.tempo.ui.theme.TempoIcons
import dev.ihtiyar.tempo.ui.theme.TempoType

enum class Perm { NOTIFICATIONS, EXACT, FULL_SCREEN, BATTERY, AUTOSTART, APP_DETAILS }

/** Settings → Permissions: everything that keeps alarms and notifications on time. */
@Composable
fun PermissionsScreen(state: AppState, onBack: () -> Unit, onFixPermission: (Perm) -> Unit) {
    ScreenColumn(gap = 12.dp) {
        BackHeader(stringResource(R.string.permissions), onBack)
        PermissionsSection(state, onFixPermission)
    }
}

@Composable
private fun PermRow(title: String, sub: String, ok: Boolean, onFix: () -> Unit) {
    val c = Tempo.colors
    SettingRow(title, sub) {
        if (ok) {
            Icon(TempoIcons.Check, stringResource(R.string.granted), Modifier.size(20.dp), tint = c.success)
        } else {
            TempoButton(stringResource(R.string.allow), onFix, kind = ButtonKind.Soft, height = 36.dp)
        }
    }
}

/** Permissions that keep alarms on time, with the phone-brand autostart guide. */
@Composable
fun PermissionsSection(state: AppState, onFixPermission: (Perm) -> Unit) {
    val c = Tempo.colors
    var guide by remember { mutableStateOf(false) }
    val p = state.permissions
    SectionLabel(stringResource(R.string.background_title))
    TempoCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(TempoIcons.Shield, null, Modifier.size(22.dp), tint = if (p.allGood && p.batteryUnrestricted) c.success else c.accent)
            Text(stringResource(R.string.background_text), Modifier.weight(1f), style = TempoType.body, color = c.text2)
        }
        Divider()
        PermRow(stringResource(R.string.perm_notifications), stringResource(R.string.perm_notifications_sub), p.notifications) { onFixPermission(Perm.NOTIFICATIONS) }
        Divider()
        PermRow(stringResource(R.string.perm_exact), stringResource(R.string.perm_exact_sub), p.exactAlarms) { onFixPermission(Perm.EXACT) }
        Divider()
        PermRow(stringResource(R.string.perm_fullscreen), stringResource(R.string.perm_fullscreen_sub), p.fullScreen) { onFixPermission(Perm.FULL_SCREEN) }
        Divider()
        PermRow(stringResource(R.string.perm_battery), stringResource(R.string.perm_battery_sub), p.batteryUnrestricted) { onFixPermission(Perm.BATTERY) }
        Divider()
        SettingRow(stringResource(R.string.perm_autostart), stringResource(R.string.perm_autostart_sub)) {
            TempoButton(stringResource(R.string.how_to), { guide = true }, kind = ButtonKind.Soft, height = 36.dp)
        }
    }

    if (guide) {
        val brand = android.os.Build.MANUFACTURER.lowercase()
        val steps = when {
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> R.string.guide_oppo
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> R.string.guide_xiaomi
            brand.contains("samsung") -> R.string.guide_samsung
            brand.contains("huawei") || brand.contains("honor") -> R.string.guide_huawei
            brand.contains("vivo") || brand.contains("iqoo") -> R.string.guide_vivo
            else -> R.string.guide_generic
        }
        TempoDialog(
            title = stringResource(R.string.guide_title, android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }),
            onDismiss = { guide = false },
            dismiss = { TempoButton(stringResource(R.string.close), { guide = false }, kind = ButtonKind.Ghost) },
        ) {
            Text(stringResource(steps), style = TempoType.body.copy(lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)), color = c.text)
            TempoButton(stringResource(R.string.open_app_info), { onFixPermission(Perm.APP_DETAILS) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, height = 44.dp)
            TempoButton(stringResource(R.string.open_autostart), { onFixPermission(Perm.AUTOSTART) }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 44.dp)
            TempoButton(stringResource(R.string.perm_battery), { onFixPermission(Perm.BATTERY) }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 44.dp)
        }
    }
}
