package app.oglauncher.home.settings

import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.oglauncher.core.data.OgSettings
import app.oglauncher.core.data.SettingsRepository
import app.oglauncher.core.design.Accent
import app.oglauncher.core.design.Og
import app.oglauncher.core.design.OgTheme
import app.oglauncher.core.design.tilt
import app.oglauncher.home.R
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repository: SettingsRepository) : ViewModel() {
    val settings = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, OgSettings())
    fun setAccent(accent: Accent) = viewModelScope.launch { repository.setAccent(accent.name) }
    fun setLight(light: Boolean) = viewModelScope.launch { repository.setLightTheme(light) }
    fun setMoreTiles(more: Boolean) = viewModelScope.launch { repository.setMoreTiles(more) }
}

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {
    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = settings.lightTheme
                isAppearanceLightNavigationBars = settings.lightTheme
            }
            OgTheme(Accent.named(settings.accent), settings.lightTheme) {
                SettingsScreen(settings, viewModel::setAccent, viewModel::setLight, viewModel::setMoreTiles)
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: OgSettings,
    onAccent: (Accent) -> Unit,
    onLight: (Boolean) -> Unit,
    onMoreTiles: (Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Og.colors.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = Og.wp(24), vertical = Og.wp(12)),
    ) {
        BasicText(stringResource(R.string.settings_header), style = Og.text(20f, FontWeight.SemiBold))
        BasicText(stringResource(R.string.settings_title), Modifier.offset(x = -Og.wp(3)), style = Og.text(60f, FontWeight.Light), maxLines = 1, softWrap = false)
        Spacer(Modifier.height(Og.wp(18)))
        HomeSection()
        Heading(R.string.accent_colour)
        AccentPicker(Accent.named(settings.accent), onAccent)
        Toggle(R.string.light_background, settings.lightTheme, onLight)
        Toggle(R.string.more_tiles, settings.moreTiles, onMoreTiles)
        BasicText(stringResource(R.string.more_tiles_help), style = Og.text(19f, color = Og.colors.subtle))
        Spacer(Modifier.height(Og.wp(48)))
    }
}

@Composable
private fun HomeSection() {
    val context = LocalContext.current
    val roles = remember { context.getSystemService(RoleManager::class.java) }
    var isHome by remember { mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_HOME)) }
    LifecycleResumeEffect(Unit) {
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(StartActivityForResult()) {
        isHome = roles.isRoleHeld(RoleManager.ROLE_HOME)
    }
    BasicText(
        stringResource(if (isHome) R.string.home_is_set else R.string.home_not_set),
        style = Og.text(22f, color = Og.colors.subtle),
    )
    TextButton(stringResource(if (isHome) R.string.change_home else R.string.set_home)) {
        if (isHome) {
            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } else {
            request.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
        }
    }
    if (!isHome) {
        TextButton(stringResource(R.string.preview)) {
            context.startActivity(Intent(context, app.oglauncher.home.MainActivity::class.java))
        }
    }
}

@Composable
private fun TextButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(top = Og.wp(14))
            .tilt()
            .border(Og.wp(2.5f), Og.colors.foreground)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick)
            .padding(Og.wp(18), Og.wp(9)),
    ) { BasicText(text, style = Og.text(22f, FontWeight.SemiBold)) }
}

@Composable
private fun Heading(text: Int) = BasicText(
    stringResource(text),
    Modifier.padding(top = Og.wp(30), bottom = Og.wp(12)),
    style = Og.text(22f, color = Og.colors.subtle),
)

@Composable
private fun AccentPicker(current: Accent, onPick: (Accent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Og.wp(12))) {
        Accent.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Og.wp(12))) {
                row.forEach { accent ->
                    Box(
                        Modifier
                            .tilt()
                            .size(Og.wp(99))
                            .background(accent.color)
                            .then(if (accent == current) Modifier.border(Og.wp(5), Og.colors.foreground) else Modifier)
                            .clickable(remember { MutableInteractionSource() }, null) { onPick(accent) }
                            .semantics {
                                contentDescription = accent.name
                                selected = accent == current
                            },
                    )
                }
            }
        }
    }
}

/** The rectangular Windows Phone switch. */
@Composable
private fun Toggle(label: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange)
            .padding(top = Og.wp(26), bottom = Og.wp(8)),
    ) {
        BasicText(stringResource(label), style = Og.text(20f, color = Og.colors.subtle))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            BasicText(stringResource(if (on) R.string.on else R.string.off), style = Og.text(32f))
            Box(Modifier.size(Og.wp(87), Og.wp(36))) {
                Box(
                    Modifier.fillMaxSize().padding(vertical = Og.wp(2)).border(Og.wp(2.5f), Og.colors.foreground)
                        .padding(Og.wp(5)).background(if (on) Og.colors.accent else Og.colors.background),
                )
                Box(
                    Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                        .size(Og.wp(18), Og.wp(36)).background(Og.colors.background)
                        .padding(horizontal = Og.wp(3)).background(Og.colors.foreground),
                )
            }
        }
    }
}
