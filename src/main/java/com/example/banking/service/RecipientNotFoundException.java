package com.example.banking.service;

public class RecipientNotFoundException extends RuntimeException {

    public RecipientNotFoundException() {
        super("Recipient not found");
    }
}
