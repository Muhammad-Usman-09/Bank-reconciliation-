package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.ReconciliationViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ReconciliationViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainAppContent(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MainAppContent(viewModel: ReconciliationViewModel) {
    val uiState by viewModel.uiState.collectAsState()

    Crossfade(
        targetState = uiState.currentScreen,
        label = "screen_transition",
        modifier = Modifier.fillMaxSize()
    ) { screen ->
        when (screen) {
            AppScreen.UPLOAD -> UploadScreen(viewModel = viewModel)
            AppScreen.REVIEW -> ReviewScreen(viewModel = viewModel)
            AppScreen.RESULTS -> ResultsScreen(viewModel = viewModel)
            AppScreen.HISTORY -> HistoryScreen(viewModel = viewModel)
            AppScreen.HELP -> HelpScreen(viewModel = viewModel)
        }
    }
}
