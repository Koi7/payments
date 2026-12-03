package com.example.banking.service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Приводит контакты к форматам хранения: email в нижнем регистре и телефоны
 * в формате {@code 7XXXXXXXXXX}.
 */
public final class ContactNormalizer {

    private static final Pattern PHONE_CHARACTERS = Pattern.compile("^[+0-9()\\-\\s]+$");
    private static final Pattern EMAIL_FORMAT =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private ContactNormalizer() {
    }

    public static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        String trimmed = email.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    /**
     * Принимает {@code +7XXXXXXXXXX}, {@code 8XXXXXXXXXX} и {@code 7XXXXXXXXXX}
     * с необязательными пробелами, скобками и дефисами.
     *
     * @throws IllegalArgumentException если значение не удаётся нормализовать
     */
    public static String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }
        String trimmed = phone.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (!PHONE_CHARACTERS.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Phone contains unsupported characters");
        }
        String digits = trimmed.replaceAll("\\D", "");
        if (digits.length() != 11) {
            throw new IllegalArgumentException("Phone must contain 11 digits");
        }
        if (digits.charAt(0) == '8') {
            return "7" + digits.substring(1);
        }
        if (digits.charAt(0) != '7') {
            throw new IllegalArgumentException("Phone must start with +7, 8 or 7");
        }
        return digits;
    }

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_FORMAT.matcher(email).matches();
    }
}
