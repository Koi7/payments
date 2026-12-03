package com.example.banking.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "PhoneContact", description = "Phone contact of a user")
public class PhoneContactResponse {

    @Schema(example = "1")
    private Long id;

    @Schema(example = "79001112233", pattern = "^7[0-9]{10}$")
    private String phone;
}
