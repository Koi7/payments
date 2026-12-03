package com.example.banking.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(name = "EmailRequest", description = "Email to add or replace")
public class EmailRequest {

    @NotBlank
    @Size(max = 200)
    @Schema(format = "email", example = "alice.new@example.com", maxLength = 200)
    private String email;
}
