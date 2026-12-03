package com.example.banking.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class TransferMetrics {

    private final Counter success;
    private final Counter replayed;
    private final Counter rejected;

    public TransferMetrics(MeterRegistry registry) {
        this.success = Counter.builder("banking.transfers")
                .description("Completed money transfers")
                .tag("outcome", "success")
                .register(registry);
        this.replayed = Counter.builder("banking.transfers")
                .description("Idempotent transfer replays")
                .tag("outcome", "replayed")
                .register(registry);
        this.rejected = Counter.builder("banking.transfers")
                .description("Rejected money transfers")
                .tag("outcome", "rejected")
                .register(registry);
    }

    public void success() {
        success.increment();
    }

    public void replayed() {
        replayed.increment();
    }

    public void rejected() {
        rejected.increment();
    }
}
