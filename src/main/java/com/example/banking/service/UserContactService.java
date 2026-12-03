package com.example.banking.service;

import com.example.banking.api.dto.EmailContactResponse;
import com.example.banking.api.dto.PhoneContactResponse;
import com.example.banking.api.mapper.UserMapper;
import com.example.banking.config.CacheConfig;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.persistence.EntityNotFoundException;

/**
 * CRUD контактов аутентифицированного пользователя.
 *
 * <p>Каждое изменение блокирует строку владельца в {@code users}, нормализует
 * значение, полагается на глобальные уникальные индексы как последнюю защиту
 * от дубликатов и планирует сброс кэша только после коммита транзакции.
 * Удаление последнего контакта типа запрещено; замена разрешена, потому что
 * количество контактов не уменьшается.</p>
 */
@Service
public class UserContactService {

    private static final Logger log = LoggerFactory.getLogger(UserContactService.class);

    private final UserRepository userRepository;
    private final EmailDataRepository emailDataRepository;
    private final PhoneDataRepository phoneDataRepository;
    private final UserMapper userMapper;
    private final CacheManager cacheManager;

    public UserContactService(UserRepository userRepository,
                              EmailDataRepository emailDataRepository,
                              PhoneDataRepository phoneDataRepository,
                              UserMapper userMapper,
                              CacheManager cacheManager) {
        this.userRepository = userRepository;
        this.emailDataRepository = emailDataRepository;
        this.phoneDataRepository = phoneDataRepository;
        this.userMapper = userMapper;
        this.cacheManager = cacheManager;
    }

    @Transactional
    public EmailContactResponse addEmail(Long userId, String email) {
        lockUser(userId);
        String normalized = normalizeEmail(email);
        if (emailDataRepository.findByEmail(normalized).isPresent()) {
            throw new EmailAlreadyInUseException();
        }

        EmailData data = new EmailData();
        data.setUserId(userId);
        data.setEmail(normalized);
        try {
            data = emailDataRepository.saveAndFlush(data);
        } catch (DataIntegrityViolationException ex) {
            throw new EmailAlreadyInUseException();
        }

        evictAfterCommit(userId);
        log.info("Email добавлен userId={} contactId={}", userId, data.getId());
        return userMapper.toEmail(data);
    }

    @Transactional
    public EmailContactResponse replaceEmail(Long userId, Long emailId, String email) {
        lockUser(userId);
        EmailData data = emailDataRepository.findByIdAndUserId(emailId, userId)
                .orElseThrow(ContactNotFoundException::new);
        String normalized = normalizeEmail(email);
        if (normalized.equals(data.getEmail())) {
            return userMapper.toEmail(data);
        }
        if (emailDataRepository.findByEmail(normalized).isPresent()) {
            throw new EmailAlreadyInUseException();
        }

        data.setEmail(normalized);
        try {
            data = emailDataRepository.saveAndFlush(data);
        } catch (DataIntegrityViolationException ex) {
            throw new EmailAlreadyInUseException();
        }

        evictAfterCommit(userId);
        log.info("Email заменён userId={} contactId={}", userId, data.getId());
        return userMapper.toEmail(data);
    }

    @Transactional
    public void deleteEmail(Long userId, Long emailId) {
        lockUser(userId);
        EmailData data = emailDataRepository.findByIdAndUserId(emailId, userId)
                .orElseThrow(ContactNotFoundException::new);
        if (emailDataRepository.countByUserId(userId) <= 1) {
            throw new LastEmailRequiredException();
        }

        emailDataRepository.delete(data);
        emailDataRepository.flush();
        evictAfterCommit(userId);
        log.info("Email удалён userId={} contactId={}", userId, emailId);
    }

    @Transactional
    public PhoneContactResponse addPhone(Long userId, String phone) {
        lockUser(userId);
        String normalized = normalizePhone(phone);
        if (phoneDataRepository.findByPhone(normalized).isPresent()) {
            throw new PhoneAlreadyInUseException();
        }

        PhoneData data = new PhoneData();
        data.setUserId(userId);
        data.setPhone(normalized);
        try {
            data = phoneDataRepository.saveAndFlush(data);
        } catch (DataIntegrityViolationException ex) {
            throw new PhoneAlreadyInUseException();
        }

        evictAfterCommit(userId);
        log.info("Телефон добавлен userId={} contactId={}", userId, data.getId());
        return userMapper.toPhone(data);
    }

    @Transactional
    public PhoneContactResponse replacePhone(Long userId, Long phoneId, String phone) {
        lockUser(userId);
        PhoneData data = phoneDataRepository.findByIdAndUserId(phoneId, userId)
                .orElseThrow(ContactNotFoundException::new);
        String normalized = normalizePhone(phone);
        if (normalized.equals(data.getPhone())) {
            return userMapper.toPhone(data);
        }
        if (phoneDataRepository.findByPhone(normalized).isPresent()) {
            throw new PhoneAlreadyInUseException();
        }

        data.setPhone(normalized);
        try {
            data = phoneDataRepository.saveAndFlush(data);
        } catch (DataIntegrityViolationException ex) {
            throw new PhoneAlreadyInUseException();
        }

        evictAfterCommit(userId);
        log.info("Телефон заменён userId={} contactId={}", userId, data.getId());
        return userMapper.toPhone(data);
    }

    @Transactional
    public void deletePhone(Long userId, Long phoneId) {
        lockUser(userId);
        PhoneData data = phoneDataRepository.findByIdAndUserId(phoneId, userId)
                .orElseThrow(ContactNotFoundException::new);
        if (phoneDataRepository.countByUserId(userId) <= 1) {
            throw new LastPhoneRequiredException();
        }

        phoneDataRepository.delete(data);
        phoneDataRepository.flush();
        evictAfterCommit(userId);
        log.info("Телефон удалён userId={} contactId={}", userId, phoneId);
    }

    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
    }

    private static String normalizeEmail(String email) {
        String normalized = ContactNormalizer.normalizeEmail(email);
        if (normalized == null) {
            throw new InvalidContactException("email", "Email must not be blank");
        }
        if (!ContactNormalizer.isValidEmail(normalized)) {
            throw new InvalidContactException("email", "Email must be a well-formed email address");
        }
        return normalized;
    }

    private static String normalizePhone(String phone) {
        try {
            String normalized = ContactNormalizer.normalizePhone(phone);
            if (normalized == null) {
                throw new InvalidContactException("phone", "Phone must not be blank");
            }
            return normalized;
        } catch (IllegalArgumentException ex) {
            throw new InvalidContactException("phone",
                    "Phone must be +7XXXXXXXXXX, 8XXXXXXXXXX or 7XXXXXXXXXX");
        }
    }

    private void evictAfterCommit(Long userId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            evictCaches(userId);
                        }
                    });
        } else {
            evictCaches(userId);
        }
    }

    private void evictCaches(Long userId) {
        try {
            Cache publicUser = cacheManager.getCache(CacheConfig.PUBLIC_USER_CACHE);
            if (publicUser != null) {
                unwrap(publicUser).evict(userId);
            }
            Cache userSearch = cacheManager.getCache(CacheConfig.USER_SEARCH_CACHE);
            if (userSearch != null) {
                unwrap(userSearch).clear();
            }
        } catch (RuntimeException ex) {
            // Redis необязателен; неудачный сброс кэша не должен превращать
            // зафиксированное изменение контакта в ошибку для клиента.
            log.warn("Не удалось сбросить кэш для userId={} ({})",
                    userId, ex.getClass().getSimpleName());
        }
    }

    /**
     * Менеджер кэша учитывает транзакции, поэтому его декоратор отложил бы
     * сброс, вызванный из {@code afterCommit}, до фазы синхронизации, которая
     * уже прошла. Прямой сброс целевого кэша сохраняет гарантию «только после
     * коммита» и не теряет операцию.
     */
    private static Cache unwrap(Cache cache) {
        if (cache instanceof TransactionAwareCacheDecorator) {
            return ((TransactionAwareCacheDecorator) cache).getTargetCache();
        }
        return cache;
    }
}
