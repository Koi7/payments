package com.example.banking.api.error;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FieldError {

    private final String field;
    private final String message;
}
