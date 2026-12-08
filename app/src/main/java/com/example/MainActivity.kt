package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.tipcalculator.TipCalculatorScreen
import com.example.tipcalculator.TipCalculatorViewModel
import com.example.ui.theme.CareerHubTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CareerHubTheme {
                TipCalculatorApp()
            }
        }
    }
}

@Composable
fun TipCalculatorApp(
    viewModel: TipCalculatorViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    TipCalculatorScreen(
        state = state,
        onBillChange = viewModel::onBillInputChanged,
        onTipSliderChange = viewModel::onTipPercentChanged,
        onTipPresetSelect = viewModel::onTipPercentSelected,
        onDecrementPeople = viewModel::decrementPeople,
        onIncrementPeople = viewModel::incrementPeople,
        onLoadSample = viewModel::loadSampleCalculation,
        onReset = viewModel::reset
    )
}
