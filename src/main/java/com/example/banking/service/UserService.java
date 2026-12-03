package com.example.banking.service;

import com.example.banking.api.dto.PublicUserResponse;
import com.example.banking.api.dto.UserProfileResponse;
import com.example.banking.api.mapper.UserMapper;
import com.example.banking.config.CacheConfig;
import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityNotFoundException;
import java.util.List;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final EmailDataRepository emailDataRepository;
    private final PhoneDataRepository phoneDataRepository;
    private final UserMapper userMapper;

    public UserService(UserRepository userRepository,
                       AccountRepository accountRepository,
                       EmailDataRepository emailDataRepository,
                       PhoneDataRepository phoneDataRepository,
                       UserMapper userMapper) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.emailDataRepository = emailDataRepository;
        this.phoneDataRepository = phoneDataRepository;
        this.userMapper = userMapper;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new EntityNotFoundException("Account not found for user: " + userId));
        List<EmailData> emails = emailDataRepository.findByUserIdOrderById(userId);
        List<PhoneData> phones = phoneDataRepository.findByUserIdOrderById(userId);

        log.info("Прочитан профиль userId={}", userId);
        return userMapper.toProfile(user, account, emails, phones);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.PUBLIC_USER_CACHE, key = "#userId")
    public PublicUserResponse getPublicUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        List<EmailData> emails = emailDataRepository.findByUserIdOrderById(userId);
        List<PhoneData> phones = phoneDataRepository.findByUserIdOrderById(userId);

        log.debug("Прочитан публичный профиль userId={}", userId);
        return userMapper.toPublic(user, emails, phones);
    }
}
