package com.example.banking.service;

public class LastEmailRequiredException extends RuntimeException {

    public LastEmailRequiredException() {
        super("At least one email is required");
    }
}
