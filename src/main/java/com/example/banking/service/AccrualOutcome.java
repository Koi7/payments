package com.example.banking.service;

/**
 * Результат обработки одного счёта в цикле начисления процентов.
 */
public enum AccrualOutcome {
    CHANGED,
    AT_CAP,
    UNCHANGED,
    SKIPPED
}
