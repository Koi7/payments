package com.example.banking.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Чистое правило роста для задания автоматического начисления.
 *
 * <p>{@code cap = initialDeposit * 2.07} с округлением до копеек по
 * {@link RoundingMode#HALF_UP}. Если текущий баланс ниже предела, следующий
 * баланс равен {@code min(balance + round(balance * 0.10), cap)}; иначе
 * баланс возвращается без изменений, чтобы входящий перевод мог оставить
 * его выше предела.</p>
 */
@Component
public class BalanceGrowthCalculator {

    static final BigDecimal GROWTH_RATE = new BigDecimal("0.10");
    static final BigDecimal CAP_MULTIPLIER = new BigDecimal("2.07");
    private static final int SCALE = 2;

    public BigDecimal calculate(BigDecimal balance, BigDecimal initialDeposit) {
        Objects.requireNonNull(balance, "balance is required");
        Objects.requireNonNull(initialDeposit, "initialDeposit is required");
        if (balance.signum() < 0 || initialDeposit.signum() < 0) {
            throw new IllegalArgumentException("balance and initialDeposit must not be negative");
        }

        BigDecimal cap = capFor(initialDeposit);
        if (balance.compareTo(cap) >= 0) {
            return balance;
        }

        BigDecimal growth = balance.multiply(GROWTH_RATE).setScale(SCALE, RoundingMode.HALF_UP);
        return balance.add(growth).min(cap);
    }

    public BigDecimal capFor(BigDecimal initialDeposit) {
        Objects.requireNonNull(initialDeposit, "initialDeposit is required");
        if (initialDeposit.signum() < 0) {
            throw new IllegalArgumentException("initialDeposit must not be negative");
        }
        return initialDeposit.multiply(CAP_MULTIPLIER).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
