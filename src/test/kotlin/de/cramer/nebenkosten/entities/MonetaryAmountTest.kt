package de.cramer.nebenkosten.entities

import de.cramer.nebenkosten.testsupport.assertMoney
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.RoundingMode.CEILING
import java.math.RoundingMode.DOWN
import java.math.RoundingMode.FLOOR
import java.math.RoundingMode.UP

class MonetaryAmountTest {

    private fun money(value: String) = MonetaryAmount(BigDecimal(value))

    @Test
    fun `rounding up a positive amount goes away from zero`() {
        assertThat(money("333.333333").round(2, UP).amount).isEqualByComparingTo("333.34")
    }

    @Test
    fun `rounding up ignores an error below the tolerance`() {
        // 2.000001 is within NEGLIGIBLE_ERROR (0.00001) of 2.00 and must not become 2.01
        assertThat(money("2.000001").round(2, UP).amount).isEqualByComparingTo("2.00")
    }

    @Test
    fun `rounding up a negative amount goes away from zero`() {
        assertThat(money("-333.333333").round(2, UP).amount).isEqualByComparingTo("-333.34")
    }

    @Test
    fun `rounding down a negative amount goes towards zero`() {
        assertThat(money("-333.339").round(2, DOWN).amount).isEqualByComparingTo("-333.33")
    }

    @Test
    fun `ceiling rounds a positive amount up`() {
        assertThat(money("1.001").round(2, CEILING).amount).isEqualByComparingTo("1.01")
    }

    @Test
    fun `floor rounds a positive amount down`() {
        assertThat(money("1.009").round(2, FLOOR).amount).isEqualByComparingTo("1.00")
    }

    @Test
    fun `floor rounds a negative amount towards negative infinity`() {
        assertThat(money("-1.001").round(2, FLOOR).amount).isEqualByComparingTo("-1.01")
    }

    @Test
    fun `integer part of a positive amount`() {
        assertThat(money("12.34").integerPart()).isEqualByComparingTo("12")
    }

    @Test
    fun `integer part of a negative amount truncates towards zero`() {
        assertThat(money("-12.34").integerPart()).isEqualByComparingTo("-12")
    }

    @Test
    fun `plus adds amounts`() {
        assertMoney(MonetaryAmount(10L) + MonetaryAmount(5.5), "15.5")
    }

    @Test
    fun `minus subtracts amounts`() {
        assertThat((MonetaryAmount(10L) - MonetaryAmount(5.5)).compareTo(money("4.5"))).isZero()
    }

    @Test
    fun `times multiplies amount`() {
        assertThat((MonetaryAmount(5.5) * 2).compareTo(MonetaryAmount(11L))).isZero()
    }

    @Test
    fun `div divides amount`() {
        assertThat((MonetaryAmount(10L) / 4).compareTo(MonetaryAmount(2.5))).isZero()
    }
}
