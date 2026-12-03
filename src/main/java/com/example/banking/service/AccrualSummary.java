package com.example.banking.service;

import lombok.Builder;
import lombok.Getter;

/**
 * Итог одного цикла начисления.
 */
@Getter
@Builder
public class AccrualSummary {

    private final int processed;
    private final int changed;
    private final int atCap;
    private final int unchanged;
    private final int skipped;
    private final int failed;
    private final long durationMs;
}
