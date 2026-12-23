package app.oglauncher.home.focus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.AppRepository
import app.oglauncher.core.data.LimitRepository
import app.oglauncher.core.data.LockRepository
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.RunningLock
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.data.db.AppRow
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.TileStyle
import app.oglauncher.core.design.tileSurface
import app.oglauncher.core.domain.limits.LimitEngine
import app.oglauncher.home.MainActivity
import app.oglauncher.home.R
import app.oglauncher.home.art.AppArtLoader
import app.oglauncher.home.art.AppSymbol
import app.oglauncher.home.art.LocalAppArt
import app.oglauncher.home.art.rememberAppArt
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Block(val packageName: String, val ruleId: Long?, val snoozesLeft: Int = 0)
data class BlockState(val settings: OgSettings = OgSettings(), val block: Block? = null, val app: AppRow? = null, val lock: RunningLock? = null)

@HiltViewModel
class BlockViewModel @Inject constructor(
    settings: SettingsRepository,
    apps: AppRepository,
    locks: LockRepository,
    private val limits: LimitRepository,
    val art: AppArtLoader,
) : ViewModel() {
    private val block = MutableStateFlow<Block?>(null)

    val state = combine(settings.settings, block, apps.installed, locks.running) { options, current, installed, lock ->
        BlockState(options, current, installed.firstOrNull { it.packageName == current?.packageName }, lock)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BlockState())

    fun show(packageName: String, ruleId: Long?) = viewModelScope.launch {
        block.value = Block(packageName, ruleId, ruleId?.let { limits.snoozesLeft(it) } ?: 0)
    }

    fun snooze(then: () -> Unit) = viewModelScope.launch {
        block.value?.ruleId?.let { limits.snooze(it) }
        then()
    }
}

/** The page that takes the place of an app that is locked or used up. */
@AndroidEntryPoint
class BlockActivity : ComponentActivity() {
    private val viewModel: BlockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        read(intent)
        // Back would return to the blocked app.
        onBackPressedDispatcher.addCallback(this) { goToStart() }
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = state.settings.lightTheme
                isAppearanceLightNavigationBars = state.settings.lightTheme
            }
            CompositionLocalProvider(LocalAppArt provides viewModel.art) {
                OgTheme(Accent.named(state.settings.accent), state.settings.lightTheme, state.settings.softTiles, TileStyle.named(state.settings.tileStyle)) {
                    BlockScreen(state, ::goToStart) { viewModel.snooze(::returnToApp) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        val packageName = intent.getStringExtra(PACKAGE) ?: return finish()
        viewModel.show(packageName, intent.getLongExtra(RULE, -1).takeIf { it >= 0 })
    }

    private fun goToStart() {
        startActivity(Intent(this, MainActivity::class.java).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun returnToApp() {
        viewModel.state.value.block?.let { packageManager.getLaunchIntentForPackage(it.packageName) }?.let(::startActivity)
        finish()
    }

    companion object {
        private const val PACKAGE = "package"
        private const val RULE = "rule"

        fun intent(context: Context, packageName: String, ruleId: Long?): Intent = Intent(context, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra(PACKAGE, packageName)
            .putExtra(RULE, ruleId ?: -1)
    }
}

@Composable
private fun BlockScreen(state: BlockState, onStart: () -> Unit, onSnooze: () -> Unit) {
    val block = state.block
    Box(Modifier.fillMaxSize().background(Og.colors.background).systemBarsPadding().padding(Og.wp(24))) {
        if (block == null) return@Box
        Column(Modifier.padding(top = Og.wp(70)), Arrangement.spacedBy(Og.wp(14))) {
            Box(Modifier.size(Og.wp(110)).tileSurface()) { AppSymbol(state.app?.let { rememberAppArt(it) }, Og.wp(56)) }
            val name = state.app?.label ?: block.packageName
            BasicText(
                stringResource(if (block.ruleId == null) R.string.blocked_by_lock else R.string.blocked_by_limit, name),
                style = Og.text(44f, FontWeight.Light),
            )
            if (block.ruleId == null) {
                state.lock?.let { Countdown(it, 72f) }
            } else {
                BasicText(stringResource(R.string.blocked_by_limit_text), style = Og.text(23f, color = Og.colors.subtle))
            }
            WideButton(stringResource(R.string.back_to_start), onStart, filled = true)
            if (block.snoozesLeft > 0) {
                WideButton(stringResource(R.string.snooze, LimitEngine.SNOOZE_MINUTES, block.snoozesLeft), onSnooze)
            }
        }
    }
}

/** Milliseconds left in [lock] at this moment. */
fun RunningLock.leftNow(): Long = (timer.remaining - (SystemClock.elapsedRealtime() - timer.saved.elapsed)).coerceIn(0, timer.remaining)
