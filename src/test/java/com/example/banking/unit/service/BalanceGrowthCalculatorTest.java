package com.example.banking.unit.service;

import com.example.banking.service.BalanceGrowthCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BalanceGrowthCalculatorTest {

    private final BalanceGrowthCalculator calculator = new BalanceGrowthCalculator();

    @Test
    void oneCycleGrowsHundredToHundredTen() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("100.00"), new BigDecimal("100.00"));

        assertThat(result).isEqualByComparingTo("110.00");
        assertThat(result.scale()).isEqualTo(2);
    }

    @Test
    void secondCycleGrowsHundredTenToHundredTwentyOne() {
        BigDecimal afterFirst = calculator.calculate(
                new BigDecimal("100.00"), new BigDecimal("100.00"));
        BigDecimal afterSecond = calculator.calculate(afterFirst, new BigDecimal("100.00"));

        assertThat(afterFirst).isEqualByComparingTo("110.00");
        assertThat(afterSecond).isEqualByComparingTo("121.00");
    }

    @Test
    void growthIsCappedAtTwoHundredSevenPercent() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("200.00"), new BigDecimal("100.00"));

        assertThat(result).isEqualByComparingTo("207.00");
        assertThat(result.scale()).isEqualTo(2);
    }

    @Test
    void balanceJustBelowCapIsRaisedToCapWithoutOvershoot() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("206.99"), new BigDecimal("100.00"));

        assertThat(result).isEqualByComparingTo("207.00");
    }

    @Test
    void balanceExactlyAtCapStaysUnchanged() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("207.00"), new BigDecimal("100.00"));

        assertThat(result).isEqualByComparingTo("207.00");
    }

    @Test
    void balanceAboveCapIsNotReduced() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("250.00"), new BigDecimal("100.00"));

        assertThat(result).isEqualByComparingTo("250.00");
    }

    @Test
    void zeroBalanceStaysZero() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("0.00"), new BigDecimal("100.00"));

        assertThat(result).isEqualByComparingTo("0.00");
    }

    @Test
    void zeroInitialDepositMeansZeroCapAndNoGrowth() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("0.00"), new BigDecimal("0.00"));

        assertThat(result).isEqualByComparingTo("0.00");
    }

    @Test
    void growthRoundsHalfUpToKopecks() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("0.05"), new BigDecimal("100.00"));

        // 0.05 * 0.10 = 0.005 -> 0.01 при округлении HALF_UP
        assertThat(result).isEqualByComparingTo("0.06");
    }

    @Test
    void growthBelowHalfKopeckDoesNotChangeBalance() {
        BigDecimal result = calculator.calculate(
                new BigDecimal("0.04"), new BigDecimal("100.00"));

        // 0.04 * 0.10 = 0.004 -> 0.00 при округлении HALF_UP
        assertThat(result).isEqualByComparingTo("0.04");
    }

    @Test
    void capAlsoRoundsHalfUpToKopecks() {
        // 100.01 * 2.07 = 207.0207 -> 207.02 при округлении HALF_UP
        assertThat(calculator.capFor(new BigDecimal("100.01")))
                .isEqualByComparingTo("207.02");
        assertThat(calculator.calculate(new BigDecimal("207.01"), new BigDecimal("100.01")))
                .isEqualByComparingTo("207.02");
    }

    @Test
    void negativeValuesAreRejected() {
        assertThatThrownBy(() -> calculator.calculate(
                new BigDecimal("-0.01"), new BigDecimal("100.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.capFor(new BigDecimal("-100.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
