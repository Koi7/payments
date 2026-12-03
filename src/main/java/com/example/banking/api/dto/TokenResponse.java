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
@Schema(name = "TokenResponse", description = "Bearer token issued after successful login")
public class TokenResponse {

    @Schema(description = "HS256 JWT containing the userId claim",
            example = "eyJhbGciOiJIUzI1NiJ9.eyJ1c2VySWQiOjEsImlhdCI6MTc2NDU2MDAwMCwiZXhwIjoxNzY0NjQ2NDAwfQ.signature")
    private String accessToken;

    @Schema(description = "Token type", example = "Bearer", allowableValues = "Bearer")
    private String tokenType;

    @Schema(description = "Token lifetime in seconds", example = "86400")
    private long expiresInSeconds;
}
