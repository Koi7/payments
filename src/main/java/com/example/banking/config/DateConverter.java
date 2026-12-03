package com.example.banking.config;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

@Component
public class DateConverter implements Converter<String, LocalDate> {

    private static final DateTimeFormatter DOT_FORMAT = DateTimeFormatter.ofPattern("dd.MM.uuuu");

    @Override
    public LocalDate convert(String source) {
        if (source == null) {
            return null;
        }
        String value = source.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Date must not be empty");
        }
        try {
            return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ignored) {
            // Далее пробуем формат DD.MM.YYYY из задания.
        }
        try {
            return LocalDate.parse(value, DOT_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Date must be ISO-8601 or DD.MM.YYYY", ex);
        }
    }
}
