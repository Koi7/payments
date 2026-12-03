package com.example.banking.unit.service;

import com.example.banking.api.dto.EmailContactResponse;
import com.example.banking.api.dto.PhoneContactResponse;
import com.example.banking.api.mapper.UserMapper;
import com.example.banking.config.CacheConfig;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import com.example.banking.service.ContactNotFoundException;
import com.example.banking.service.EmailAlreadyInUseException;
import com.example.banking.service.InvalidContactException;
import com.example.banking.service.LastEmailRequiredException;
import com.example.banking.service.LastPhoneRequiredException;
import com.example.banking.service.PhoneAlreadyInUseException;
import com.example.banking.service.UserContactService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserContactServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailDataRepository emailDataRepository;

    @Mock
    private PhoneDataRepository phoneDataRepository;

    @Mock
    private UserMapper userMapper;

    @Mock
    private CacheManager cacheManager;

    @Mock
    private Cache publicUserCache;

    @Mock
    private Cache userSearchCache;

    @InjectMocks
    private UserContactService userContactService;

    @Test
    void addEmailNormalizesBeforeCheckingAndSaving() {
        stubLockedUser();
        when(emailDataRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(emailDataRepository.saveAndFlush(any(EmailData.class))).thenAnswer(invocation -> {
            EmailData data = invocation.getArgument(0);
            data.setId(10L);
            return data;
        });
        when(userMapper.toEmail(any(EmailData.class))).thenAnswer(invocation -> {
            EmailData data = invocation.getArgument(0);
            return EmailContactResponse.builder()
                    .id(data.getId())
                    .email(data.getEmail())
                    .build();
        });

        EmailContactResponse response = userContactService.addEmail(
                USER_ID, "  NEW@Example.com ");

        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getEmail()).isEqualTo("new@example.com");
        verify(emailDataRepository).findByEmail("new@example.com");
    }

    @Test
    void addEmailRejectsDuplicateOwnedByAnyUser() {
        stubLockedUser();
        when(emailDataRepository.findByEmail("taken@example.com"))
                .thenReturn(Optional.of(email(5L, 2L, "taken@example.com")));

        assertThatThrownBy(() -> userContactService.addEmail(USER_ID, "taken@example.com"))
                .isInstanceOf(EmailAlreadyInUseException.class);
        verify(emailDataRepository, never()).saveAndFlush(any(EmailData.class));
    }

    @Test
    void addEmailTranslatesUniqueConstraintRaceToConflict() {
        stubLockedUser();
        when(emailDataRepository.findByEmail("race@example.com")).thenReturn(Optional.empty());
        when(emailDataRepository.saveAndFlush(any(EmailData.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> userContactService.addEmail(USER_ID, "race@example.com"))
                .isInstanceOf(EmailAlreadyInUseException.class);
    }

    @Test
    void addPhoneNormalizesAllSupportedFormats() {
        stubLockedUser();
        when(phoneDataRepository.findByPhone("79005554433")).thenReturn(Optional.empty());
        when(phoneDataRepository.saveAndFlush(any(PhoneData.class))).thenAnswer(invocation -> {
            PhoneData data = invocation.getArgument(0);
            data.setId(20L);
            return data;
        });
        when(userMapper.toPhone(any(PhoneData.class))).thenAnswer(invocation -> {
            PhoneData data = invocation.getArgument(0);
            return PhoneContactResponse.builder()
                    .id(data.getId())
                    .phone(data.getPhone())
                    .build();
        });

        PhoneContactResponse formatted = userContactService.addPhone(
                USER_ID, "+7 (900) 555-44-33");
        PhoneContactResponse withEight = userContactService.addPhone(
                USER_ID, "8-900-555-44-34");

        assertThat(formatted.getPhone()).isEqualTo("79005554433");
        assertThat(withEight.getPhone()).isEqualTo("79005554434");
        verify(phoneDataRepository).findByPhone("79005554433");
        verify(phoneDataRepository).findByPhone("79005554434");
    }

    @Test
    void addPhoneRejectsInvalidValue() {
        stubLockedUser();

        assertThatThrownBy(() -> userContactService.addPhone(USER_ID, "not-a-phone"))
                .isInstanceOfSatisfying(InvalidContactException.class,
                        ex -> assertThat(ex.getField()).isEqualTo("phone"));
        verify(phoneDataRepository, never()).saveAndFlush(any(PhoneData.class));
    }

    @Test
    void replacingLastEmailWithFreeValueSucceeds() {
        stubLockedUser();
        EmailData current = email(5L, USER_ID, "old@example.com");
        when(emailDataRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(current));
        when(emailDataRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(emailDataRepository.saveAndFlush(any(EmailData.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userMapper.toEmail(any(EmailData.class))).thenAnswer(invocation -> {
            EmailData data = invocation.getArgument(0);
            return EmailContactResponse.builder()
                    .id(data.getId())
                    .email(data.getEmail())
                    .build();
        });

        EmailContactResponse response = userContactService.replaceEmail(
                USER_ID, 5L, "NEW@Example.com");

        assertThat(response.getEmail()).isEqualTo("new@example.com");
        verify(emailDataRepository, never()).countByUserId(USER_ID);
    }

    @Test
    void replacementRejectsContactOwnedByAnotherUser() {
        stubLockedUser();
        when(emailDataRepository.findByIdAndUserId(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userContactService.replaceEmail(
                USER_ID, 5L, "new@example.com"))
                .isInstanceOf(ContactNotFoundException.class);
        verify(emailDataRepository, never()).saveAndFlush(any(EmailData.class));
    }

    @Test
    void replacementRejectsTakenEmailAndLeavesOriginalUnchanged() {
        stubLockedUser();
        EmailData current = email(5L, USER_ID, "old@example.com");
        when(emailDataRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(current));
        when(emailDataRepository.findByEmail("taken@example.com"))
                .thenReturn(Optional.of(email(6L, 2L, "taken@example.com")));

        assertThatThrownBy(() -> userContactService.replaceEmail(
                USER_ID, 5L, "taken@example.com"))
                .isInstanceOf(EmailAlreadyInUseException.class);
        assertThat(current.getEmail()).isEqualTo("old@example.com");
        verify(emailDataRepository, never()).saveAndFlush(any(EmailData.class));
    }

    @Test
    void deleteEmailFromSeveralSucceeds() {
        stubLockedUser();
        EmailData current = email(5L, USER_ID, "one@example.com");
        when(emailDataRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(current));
        when(emailDataRepository.countByUserId(USER_ID)).thenReturn(2L);

        userContactService.deleteEmail(USER_ID, 5L);

        verify(emailDataRepository).delete(current);
        verify(emailDataRepository).flush();
    }

    @Test
    void deleteLastEmailIsRejected() {
        stubLockedUser();
        EmailData current = email(5L, USER_ID, "last@example.com");
        when(emailDataRepository.findByIdAndUserId(5L, USER_ID))
                .thenReturn(Optional.of(current));
        when(emailDataRepository.countByUserId(USER_ID)).thenReturn(1L);

        assertThatThrownBy(() -> userContactService.deleteEmail(USER_ID, 5L))
                .isInstanceOf(LastEmailRequiredException.class);
        verify(emailDataRepository, never()).delete(any(EmailData.class));
    }

    @Test
    void deleteLastPhoneIsRejected() {
        stubLockedUser();
        PhoneData current = phone(7L, USER_ID, "79005554433");
        when(phoneDataRepository.findByIdAndUserId(7L, USER_ID))
                .thenReturn(Optional.of(current));
        when(phoneDataRepository.countByUserId(USER_ID)).thenReturn(1L);

        assertThatThrownBy(() -> userContactService.deletePhone(USER_ID, 7L))
                .isInstanceOf(LastPhoneRequiredException.class);
        verify(phoneDataRepository, never()).delete(any(PhoneData.class));
    }

    @Test
    void deletePhoneOwnedByAnotherUserIsNotFound() {
        stubLockedUser();
        when(phoneDataRepository.findByIdAndUserId(7L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userContactService.deletePhone(USER_ID, 7L))
                .isInstanceOf(ContactNotFoundException.class);
        verify(phoneDataRepository, never()).delete(any(PhoneData.class));
    }

    @Test
    void successfulContactChangeEvictsPublicProfileAndClearsSearchCache() {
        stubLockedUser();
        when(emailDataRepository.findByEmail("cache@example.com"))
                .thenReturn(Optional.empty());
        when(emailDataRepository.saveAndFlush(any(EmailData.class))).thenAnswer(invocation -> {
            EmailData data = invocation.getArgument(0);
            data.setId(30L);
            return data;
        });
        when(userMapper.toEmail(any(EmailData.class))).thenAnswer(invocation -> {
            EmailData data = invocation.getArgument(0);
            return EmailContactResponse.builder()
                    .id(data.getId())
                    .email(data.getEmail())
                    .build();
        });
        when(cacheManager.getCache(CacheConfig.PUBLIC_USER_CACHE)).thenReturn(publicUserCache);
        when(cacheManager.getCache(CacheConfig.USER_SEARCH_CACHE)).thenReturn(userSearchCache);

        userContactService.addEmail(USER_ID, "cache@example.com");

        verify(publicUserCache).evict(USER_ID);
        verify(userSearchCache).clear();
    }

    private void stubLockedUser() {
        when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user()));
    }

    private static User user() {
        User user = new User();
        user.setId(USER_ID);
        user.setName("Test User");
        user.setPasswordHash("$2a$10$hash");
        return user;
    }

    private static EmailData email(Long id, Long userId, String email) {
        EmailData data = new EmailData();
        data.setId(id);
        data.setUserId(userId);
        data.setEmail(email);
        return data;
    }

    private static PhoneData phone(Long id, Long userId, String phone) {
        PhoneData data = new PhoneData();
        data.setId(id);
        data.setUserId(userId);
        data.setPhone(phone);
        return data;
    }
}
