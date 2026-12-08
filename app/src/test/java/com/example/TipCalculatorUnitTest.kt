package com.example

import com.example.tipcalculator.TipCalculatorState
import com.example.tipcalculator.TipCalculatorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TipCalculatorUnitTest {

    @Test
    fun projectGuideTestCase_1000Bill_10Percent_4People_gives275PerPerson() {
        val state = TipCalculatorState(
            billInput = "1000",
            tipPercent = 10,
            people = 4
        )
        assertEquals(1000.0, state.billAmount, 0.0001)
        assertEquals("100.00", state.formattedTip)
        assertEquals("25.00", state.formattedTipPerPerson)
        assertEquals("1100.00", state.formattedTotal)
        assertEquals("275.00", state.formattedPerPerson)
        assertFalse(state.hasInvalidInput)
    }

    @Test
    fun emptyOrInvalidInput_treatedAsZeroAndNeverCrashes() {
        val invalidInputs = listOf("", "   ", "abc", "12.3.4", "-100", "NaN", "Infinity")
        for (raw in invalidInputs) {
            val state = TipCalculatorState(billInput = raw, tipPercent = 15, people = 2)
            assertEquals("Failed for input '$raw'", 0.0, state.billAmount, 0.0001)
            assertEquals("0.00", state.formattedTip)
            assertEquals("0.00", state.formattedTotal)
            assertEquals("0.00", state.formattedPerPerson)
        }
        assertTrue(TipCalculatorState(billInput = "abc").hasInvalidInput)
        assertFalse(TipCalculatorState(billInput = "").hasInvalidInput)
    }

    @Test
    fun peopleCount_neverGoesBelowOne_avoidingDivisionByZero() {
        val vm = TipCalculatorViewModel()
        vm.onBillInputChanged("500")
        vm.decrementPeople()
        vm.decrementPeople()
        assertEquals(1, vm.uiState.value.safePeople)
        assertEquals("550.00", vm.uiState.value.formattedPerPerson)

        val zeroPeopleState = TipCalculatorState(billInput = "200", tipPercent = 10, people = 0)
        assertEquals(1, zeroPeopleState.safePeople)
        assertEquals("220.00", zeroPeopleState.formattedPerPerson)
    }

    @Test
    fun viewModel_liveUpdatesAndSampleLoadWorkInstantly() {
        val vm = TipCalculatorViewModel()
        vm.loadSampleCalculation()
        assertEquals("1000", vm.uiState.value.billInput)
        assertEquals(10, vm.uiState.value.safeTipPercent)
        assertEquals(4, vm.uiState.value.safePeople)
        assertEquals("275.00", vm.uiState.value.formattedPerPerson)

        vm.onTipPercentChanged(20f)
        assertEquals("200.00", vm.uiState.value.formattedTip)
        assertEquals("1200.00", vm.uiState.value.formattedTotal)
        assertEquals("300.00", vm.uiState.value.formattedPerPerson)

        vm.incrementPeople()
        assertEquals(5, vm.uiState.value.safePeople)
        assertEquals("240.00", vm.uiState.value.formattedPerPerson)

        vm.reset()
        assertEquals("", vm.uiState.value.billInput)
        assertEquals(10, vm.uiState.value.safeTipPercent)
        assertEquals(1, vm.uiState.value.safePeople)
        assertEquals("0.00", vm.uiState.value.formattedPerPerson)
    }

    @Test
    fun decimalBillAndUnevenSplit_formatsExactlyTwoDecimals() {
        val state = TipCalculatorState(billInput = "123.45", tipPercent = 15, people = 3)
        // tip = 18.5175 -> 18.52, total = 141.9675 -> 141.97, perPerson = 47.3225 -> 47.32
        assertEquals("18.52", state.formattedTip)
        assertEquals("6.17", state.formattedTipPerPerson)
        assertEquals("141.97", state.formattedTotal)
        assertEquals("47.32", state.formattedPerPerson)
    }

    @Test
    fun tipPercent_isClampedBetween0And30() {
        val vm = TipCalculatorViewModel()
        vm.onTipPercentChanged(45f)
        assertEquals(30, vm.uiState.value.safeTipPercent)
        vm.onTipPercentChanged(-10f)
        assertEquals(0, vm.uiState.value.safeTipPercent)
    }
}
