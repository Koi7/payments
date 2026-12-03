package com.example.banking.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "UserProfile", description = "Owner-only profile including the account balance")
public class UserProfileResponse {

    @Schema(example = "1")
    private Long id;

    @Schema(example = "Alice Ivanova", maxLength = 500)
    private String name;

    @JsonFormat(pattern = "dd.MM.yyyy")
    @Schema(description = "Date of birth in DD.MM.YYYY format",
            pattern = "^\\d{2}\\.\\d{2}\\.\\d{4}$", example = "01.05.1990")
    private LocalDate dateOfBirth;

    private List<EmailContactResponse> emails;

    private List<PhoneContactResponse> phones;

    @Schema(description = "Current balance in RUB, two decimal places", example = "1000.00")
    private BigDecimal balance;
}
