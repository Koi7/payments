package com.example.banking.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "PublicUser", description = "Public user card; never contains a balance")
public class PublicUserResponse {

    @Schema(example = "2")
    private Long id;

    @Schema(example = "Bob Petrov", maxLength = 500)
    private String name;

    @JsonFormat(pattern = "dd.MM.yyyy")
    @Schema(description = "Date of birth in DD.MM.YYYY format",
            pattern = "^\\d{2}\\.\\d{2}\\.\\d{4}$", example = "12.11.1985")
    private LocalDate dateOfBirth;

    private List<EmailContactResponse> emails;

    private List<PhoneContactResponse> phones;
}
