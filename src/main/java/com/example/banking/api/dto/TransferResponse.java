package com.example.banking.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "TransferResponse", description = "Result of a transfer operation")
public class TransferResponse {

    @Schema(example = "10")
    private Long id;

    @Schema(example = "1")
    private Long fromUserId;

    @Schema(example = "2")
    private Long toUserId;

    @Schema(example = "250.00")
    private BigDecimal amount;

    @Schema(description = "Transfer creation time in ISO-8601 UTC",
            example = "2026-12-01T12:00:00Z")
    private Instant createdAt;

    @Schema(description = "True when this is an idempotent replay; balances were not changed again",
            example = "false")
    private boolean replayed;
}
