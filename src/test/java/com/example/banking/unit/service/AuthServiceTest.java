package com.example.banking.unit.service;

import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import com.example.banking.security.JwtService;
import com.example.banking.service.AuthService;
import com.example.banking.service.InvalidCredentialsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String PASSWORD = "Password123!";
    private static final String HASH = "$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu";

    @Mock
    private EmailDataRepository emailDataRepository;

    @Mock
    private PhoneDataRepository phoneDataRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                emailDataRepository, phoneDataRepository, userRepository, passwordEncoder, jwtService);
    }

    @Test
    void normalizesEmailBeforeLookup() {
        when(emailDataRepository.findByEmail("alice@example.com"))
                .thenReturn(Optional.of(email(1L)));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L)));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
        when(jwtService.issueToken(1L)).thenReturn("token");

        String token = authService.login("  ALICE@EXAMPLE.COM  ", PASSWORD);

        assertThat(token).isEqualTo("token");
        verify(emailDataRepository).findByEmail("alice@example.com");
        verify(phoneDataRepository, never()).findByPhone(anyString());
    }

    @Test
    void normalizesPhoneBeforeLookup() {
        when(phoneDataRepository.findByPhone("79001112233"))
                .thenReturn(Optional.of(phone(1L)));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L)));
        when(passwordEncoder.matches(PASSWORD, HASH)).thenReturn(true);
        when(jwtService.issueToken(1L)).thenReturn("token");

        String token = authService.login("+7 (900) 111-22-33", PASSWORD);

        assertThat(token).isEqualTo("token");
        verify(phoneDataRepository).findByPhone("79001112233");
        verify(emailDataRepository, never()).findByEmail(anyString());
    }

    @Test
    void wrongPasswordAndUnknownUserReturnTheSameFailure() {
        when(emailDataRepository.findByEmail("alice@example.com"))
                .thenReturn(Optional.of(email(1L)));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(1L)));

        when(emailDataRepository.findByEmail("nobody@example.com"))
                .thenReturn(Optional.empty());
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        Throwable wrongPassword = catchFailure(() -> authService.login("alice@example.com", PASSWORD));
        Throwable unknownUser = catchFailure(() -> authService.login("nobody@example.com", PASSWORD));

        assertThat(wrongPassword)
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid credentials");
        assertThat(unknownUser)
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid credentials");
        assertThat(unknownUser.getMessage()).isEqualTo(wrongPassword.getMessage());
        verify(jwtService, never()).issueToken(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void rejectsInvalidPhoneWithoutTouchingRepositories() {
        assertThatThrownBy(() -> authService.login("definitely-not-a-phone", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid credentials");

        verifyNoInteractions(emailDataRepository, phoneDataRepository, userRepository);
    }

    private static Throwable catchFailure(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        try {
            callable.call();
            throw new AssertionError("Expected InvalidCredentialsException");
        } catch (Throwable throwable) {
            return throwable;
        }
    }

    private static EmailData email(Long userId) {
        EmailData data = new EmailData();
        data.setUserId(userId);
        return data;
    }

    private static PhoneData phone(Long userId) {
        PhoneData data = new PhoneData();
        data.setUserId(userId);
        return data;
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        user.setPasswordHash(HASH);
        return user;
    }
}
