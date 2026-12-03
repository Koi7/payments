package com.example.banking.service;

/**
 * Сообщает о некорректном фильтре поиска и хранит поле запроса для отчёта.
 */
public class InvalidSearchFilterException extends RuntimeException {

    private final String field;

    public InvalidSearchFilterException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
