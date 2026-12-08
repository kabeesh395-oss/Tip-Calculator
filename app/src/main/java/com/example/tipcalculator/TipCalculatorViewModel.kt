package com.example.tipcalculator

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.roundToInt

data class TipCalculatorState(
    val billInput: String = "",
    val tipPercent: Int = 10,
    val people: Int = 1
) {
    val safeTipPercent: Int
        get() = tipPercent.coerceIn(0, 30)

    val safePeople: Int
        get() = people.coerceAtLeast(1)

    val parsedBill: Double?
        get() = billInput.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

    val hasInvalidInput: Boolean
        get() = billInput.trim().isNotEmpty() && parsedBill == null

    val billAmount: Double
        get() = parsedBill ?: 0.0

    val tipAmount: Double
        get() = billAmount * safeTipPercent / 100.0

    val totalAmount: Double
        get() = billAmount + tipAmount

    val tipPerPerson: Double
        get() = tipAmount / safePeople

    val totalPerPerson: Double
        get() = totalAmount / safePeople

    val formattedTip: String
        get() = formatTwoDecimals(tipAmount)

    val formattedTipPerPerson: String
        get() = formatTwoDecimals(tipPerPerson)

    val formattedTotal: String
        get() = formatTwoDecimals(totalAmount)

    val formattedPerPerson: String
        get() = formatTwoDecimals(totalPerPerson)

    companion object {
        fun formatTwoDecimals(value: Double): String =
            String.format(Locale.US, "%.2f", if (value.isFinite()) value else 0.0)
    }
}

class TipCalculatorViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(TipCalculatorState())
    val uiState: StateFlow<TipCalculatorState> = _uiState.asStateFlow()

    fun onBillInputChanged(input: String) {
        _uiState.update { it.copy(billInput = input) }
    }

    fun onTipPercentChanged(percent: Float) {
        val clamped = percent.roundToInt().coerceIn(0, 30)
        _uiState.update { it.copy(tipPercent = clamped) }
    }

    fun onTipPercentSelected(percent: Int) {
        _uiState.update { it.copy(tipPercent = percent.coerceIn(0, 30)) }
    }

    fun incrementPeople() {
        _uiState.update { it.copy(people = (it.safePeople + 1).coerceAtMost(99)) }
    }

    fun decrementPeople() {
        _uiState.update { it.copy(people = (it.safePeople - 1).coerceAtLeast(1)) }
    }

    fun loadSampleCalculation() {
        _uiState.value = TipCalculatorState(
            billInput = "1000",
            tipPercent = 10,
            people = 4
        )
    }

    fun reset() {
        _uiState.value = TipCalculatorState()
    }
}
