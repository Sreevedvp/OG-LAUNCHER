package app.oglauncher.home.start

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.R as DesignR
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R

/** Always at the thumb: lock mode, the hub and all apps. */
@Composable
fun Dock(onLock: () -> Unit, onHub: () -> Unit, onApps: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.navigationBarsPadding().padding(bottom = 10.dp).background(if (Og.colors.light) Color(0xFFE2E2E6) else Color(0xFF1C1C21), CircleShape).padding(6.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        DockButton(DesignR.drawable.ic_og_lock, R.string.lock_mode, Color.White, Og.colors.accent, onLock)
        DockButton(DesignR.drawable.ic_og_hub, R.string.own_nav_bar, Og.colors.foreground, null, onHub)
        DockButton(DesignR.drawable.ic_og_arrow_right, R.string.all_apps, Og.colors.foreground, null, onApps)
    }
}

@Composable
private fun DockButton(icon: Int, label: Int, tint: Color, fill: Color?, onClick: () -> Unit) {
    val description = stringResource(label)
    Box(
        Modifier.tilt().size(width = 64.dp, height = 48.dp).then(if (fill != null) Modifier.background(fill, CircleShape) else Modifier)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        Alignment.Center,
    ) { Image(painterResource(icon), null, Modifier.size(23.dp), colorFilter = ColorFilter.tint(tint)) }
}
