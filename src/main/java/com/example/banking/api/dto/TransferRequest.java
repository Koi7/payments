package com.example.banking.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "TransferRequest", description = "Transfer money from the authenticated user")
public class TransferRequest {

    @NotNull
    @Min(1)
    @Schema(description = "Recipient user id", example = "2", minimum = "1")
    private Long toUserId;

    @NotNull
    @DecimalMin("0.01")
    @DecimalMax("1000000000.00")
    @Digits(integer = 10, fraction = 2)
    @Schema(description = "Amount in RUB, at most two decimal places", example = "250.00",
            minimum = "0.01", maximum = "1000000000.00")
    private BigDecimal amount;
}
