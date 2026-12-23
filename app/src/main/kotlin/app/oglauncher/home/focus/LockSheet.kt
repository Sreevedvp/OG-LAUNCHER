package app.oglauncher.home.focus

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import app.oglauncher.core.design.Og
import app.oglauncher.home.R
import app.oglauncher.home.hub.Sheet

/** Lock mode in two taps, straight from Start. */
@Composable
fun BoxScope.LockSheet(open: Boolean, onClose: () -> Unit) = Sheet(open, onClose) {
    val context = LocalContext.current
    val model: FocusViewModel = hiltViewModel()
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var ready by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = Og.wp(24), vertical = Og.wp(14)).navigationBarsPadding()) {
        BasicText(stringResource(R.string.lock_mode), style = Og.text(44f, FontWeight.Light))
        BasicText(stringResource(R.string.lock_mode_help), Modifier.padding(bottom = Og.wp(8)), style = Og.text(19f, color = Og.colors.subtle))
        Choices(listOf(5, 15, 25, 45, 60, 90, 120, 240), minutes, ::lengthName) { minutes = it }
        Requirements(model) { ready = it }
        Column(Modifier.padding(top = Og.wp(18)), Arrangement.spacedBy(Og.wp(10))) {
            WideButton(stringResource(R.string.start_lock), { model.startLock(minutes, onClose) }, filled = true, enabled = ready)
            WideButton(stringResource(R.string.choose_allowed), { onClose(); context.startActivity(Intent(context, FocusActivity::class.java)) })
        }
    }
}

fun lengthName(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}½h"
}
