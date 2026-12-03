package com.example.banking.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "LoginRequest", description = "Email or phone number plus password")
public class LoginRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(description = "Email or phone number", example = "alice@example.com", maxLength = 200)
    private String login;

    @NotBlank
    @Size(min = 8, max = 500)
    @Schema(description = "Account password", example = "Password123!", minLength = 8, maxLength = 500)
    private String password;
}
