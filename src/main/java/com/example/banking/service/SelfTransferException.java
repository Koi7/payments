package com.example.banking.service;

public class SelfTransferException extends RuntimeException {

    public SelfTransferException() {
        super("Cannot transfer to yourself");
    }
}
