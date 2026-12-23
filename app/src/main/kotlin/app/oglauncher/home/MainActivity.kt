package app.oglauncher.home

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.oglauncher.core.design.OgColors
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: SetupViewModel = hiltViewModel()
            val ready by viewModel.databaseReady.collectAsStateWithLifecycle()
            SetupScreen(ready)
        }
    }
}

@Composable
fun SetupScreen(databaseReady: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .background(OgColors.Background)
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        BasicText(
            stringResource(R.string.setup_title),
            style = TextStyle(OgColors.Foreground, fontSize = 48.sp, fontWeight = FontWeight.Light),
        )
        Box(
            Modifier.size(180.dp).background(OgColors.Cobalt).padding(12.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            BasicText(
                stringResource(if (databaseReady) R.string.setup_ready else R.string.setup_waiting),
                style = TextStyle(OgColors.Foreground, fontSize = 16.sp),
            )
        }
    }
}
