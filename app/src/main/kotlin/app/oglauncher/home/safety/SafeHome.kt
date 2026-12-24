package app.oglauncher.home.safety

import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import app.oglauncher.core.design.Og
import app.oglauncher.home.R
import app.oglauncher.home.focus.WideButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every app, and ways out. Uses nothing the launcher stored. */
@Composable
fun SafeHome(onLeave: (freshStart: Boolean) -> Unit) {
    val context = LocalContext.current
    val launcher = remember { context.getSystemService(LauncherApps::class.java) }
    val apps by produceState(emptyList<LauncherActivityInfo>()) {
        value = withContext(Dispatchers.IO) {
            runCatching { launcher.getActivityList(null, Process.myUserHandle()).sortedBy { it.label.toString().lowercase() } }.getOrDefault(emptyList())
        }
    }
    var sure by remember { mutableStateOf(false) }
    BackHandler { }
    LazyColumn(Modifier.fillMaxSize().background(Og.colors.background).systemBarsPadding().padding(horizontal = Og.wp(24))) {
        item {
            BasicText(stringResource(R.string.safe_title), Modifier.padding(top = Og.wp(18)), style = Og.text(48f, FontWeight.Light))
            BasicText(stringResource(R.string.safe_text), Modifier.padding(vertical = Og.wp(12)), style = Og.text(20f, color = Og.colors.subtle))
            Column(Modifier.padding(bottom = Og.wp(20)), Arrangement.spacedBy(Og.wp(10))) {
                WideButton(stringResource(R.string.safe_retry), { onLeave(false) }, filled = true)
                WideButton(stringResource(R.string.change_home), { runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } })
                WideButton(stringResource(R.string.crash_open), { context.startActivity(Intent(context, CrashLogActivity::class.java)) })
                WideButton(stringResource(if (sure) R.string.safe_fresh_sure else R.string.safe_fresh), { if (sure) onLeave(true) else sure = true })
            }
        }
        items(apps, key = { it.componentName.flattenToString() }) { app ->
            BasicText(
                app.label.toString(),
                Modifier.fillMaxWidth().clickable { runCatching { launcher.startMainActivity(app.componentName, app.user, null, null) } }.padding(vertical = Og.wp(9)),
                style = Og.text(30f, FontWeight.Light),
            )
        }
    }
}
