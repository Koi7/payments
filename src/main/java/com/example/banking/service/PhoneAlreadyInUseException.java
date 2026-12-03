package com.example.banking.service;

public class PhoneAlreadyInUseException extends RuntimeException {

    public PhoneAlreadyInUseException() {
        super("Phone is already in use");
    }
}
