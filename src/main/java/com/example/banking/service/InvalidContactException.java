package com.example.banking.service;

/**
 * Сообщает о некорректном значении контакта и хранит поле запроса для отчёта.
 */
public class InvalidContactException extends RuntimeException {

    private final String field;

    public InvalidContactException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
