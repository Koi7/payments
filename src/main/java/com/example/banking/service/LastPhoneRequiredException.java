package com.example.banking.service;

public class LastPhoneRequiredException extends RuntimeException {

    public LastPhoneRequiredException() {
        super("At least one phone is required");
    }
}
