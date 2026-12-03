package com.example.banking.service;

public class ContactNotFoundException extends RuntimeException {

    public ContactNotFoundException() {
        super("Contact not found");
    }
}
