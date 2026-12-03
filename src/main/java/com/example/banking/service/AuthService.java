package com.example.banking.service;

import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import com.example.banking.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /**
     * Корректный BCrypt-хеш, который используется только для того, чтобы путь
     * неизвестного пользователя по вычислительной стоимости совпадал с путём
     * неверного пароля. Это не учётные данные ни одного пользователя.
     */
    private static final String DUMMY_HASH =
            "$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu";

    private final EmailDataRepository emailDataRepository;
    private final PhoneDataRepository phoneDataRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(EmailDataRepository emailDataRepository,
                       PhoneDataRepository phoneDataRepository,
                       UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.emailDataRepository = emailDataRepository;
        this.phoneDataRepository = phoneDataRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public String login(String login, String password) {
        try {
            return authenticate(login, password);
        } catch (InvalidCredentialsException ex) {
            log.warn("Неудачный вход: login={}", mask(login));
            throw ex;
        }
    }

    private String authenticate(String login, String password) {
        String normalizedLogin = normalizeLogin(login);
        Optional<User> user = resolveUser(normalizedLogin);
        String rawPassword = password == null ? "" : password;

        if (user.isEmpty()) {
            // Выравниваем работу для неизвестного пользователя и неверного пароля.
            passwordEncoder.matches(rawPassword, DUMMY_HASH);
            throw new InvalidCredentialsException();
        }

        if (!passwordEncoder.matches(rawPassword, user.get().getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        log.info("Успешный вход: userId={} login={}",
                user.get().getId(), mask(login));
        return jwtService.issueToken(user.get().getId());
    }

    private Optional<User> resolveUser(String normalizedLogin) {
        if (normalizedLogin.contains("@")) {
            Optional<EmailData> email = emailDataRepository.findByEmail(normalizedLogin);
            if (email.isEmpty()) {
                return Optional.empty();
            }
            return userRepository.findById(email.get().getUserId());
        }

        Optional<PhoneData> phone = phoneDataRepository.findByPhone(normalizedLogin);
        if (phone.isEmpty()) {
            return Optional.empty();
        }
        return userRepository.findById(phone.get().getUserId());
    }

    private static String normalizeLogin(String login) {
        if (login == null) {
            throw new InvalidCredentialsException();
        }
        String trimmed = login.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidCredentialsException();
        }
        if (trimmed.contains("@")) {
            return trimmed.toLowerCase(Locale.ROOT);
        }
        String phone = normalizePhone(trimmed);
        if (phone == null) {
            throw new InvalidCredentialsException();
        }
        return phone;
    }

    private static String normalizePhone(String raw) {
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.length() == 11 && digits.startsWith("7")) {
            return digits;
        }
        if (digits.length() == 11 && digits.startsWith("8")) {
            return "7" + digits.substring(1);
        }
        if (digits.length() == 10) {
            return "7" + digits;
        }
        return null;
    }

    private static String mask(String login) {
        if (login == null) {
            return "***";
        }
        String value = login.trim();
        int at = value.indexOf('@');
        if (at > 0) {
            return value.charAt(0) + "***" + value.substring(at);
        }
        String digits = value.replaceAll("[^0-9]", "");
        if (digits.length() >= 6) {
            return digits.substring(0, 3) + "***" + digits.substring(digits.length() - 2);
        }
        return "***";
    }
}
