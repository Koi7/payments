package com.example.banking.service;

import com.example.banking.api.dto.PageResponse;
import com.example.banking.api.dto.PublicUserResponse;
import com.example.banking.api.mapper.UserMapper;
import com.example.banking.config.CacheConfig;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.UserRepository;
import com.example.banking.dao.specification.UserSearchSpecifications;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Динамический постраничный поиск пользователей.
 *
 * <p>Ответ является публичной моделью чтения и никогда не содержит баланс.
 * Результаты кэшируются под {@link CacheConfig#USER_SEARCH_CACHE}; статистика
 * кэша (попадания/промахи) публикуется Micrometer как
 * {@code cache.gets{cache="userSearch",result="hit"|"miss"}}.</p>
 */
@Service
public class UserSearchService {

    private static final Logger log = LoggerFactory.getLogger(UserSearchService.class);

    private final UserRepository userRepository;
    private final EmailDataRepository emailDataRepository;
    private final PhoneDataRepository phoneDataRepository;
    private final UserMapper userMapper;
    private final Counter databaseQueries;
    private final Timer queryTimer;
    private final DistributionSummary resultSizes;

    public UserSearchService(UserRepository userRepository,
                             EmailDataRepository emailDataRepository,
                             PhoneDataRepository phoneDataRepository,
                             UserMapper userMapper,
                             MeterRegistry meterRegistry) {
        this.userRepository = userRepository;
        this.emailDataRepository = emailDataRepository;
        this.phoneDataRepository = phoneDataRepository;
        this.userMapper = userMapper;
        this.databaseQueries = meterRegistry.counter("banking.user.search.database.queries");
        this.queryTimer = Timer.builder("banking.user.search.duration")
                .description("Time spent executing a database-backed user search")
                .register(meterRegistry);
        this.resultSizes = DistributionSummary.builder("banking.user.search.page.size")
                .description("Number of users returned in a search page")
                .register(meterRegistry);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.USER_SEARCH_CACHE,
            key = "T(com.example.banking.service.UserSearchService)"
                    + ".searchCacheKey(#name, #dateOfBirth, #phone, #email, #page, #size)")
    public PageResponse<PublicUserResponse> search(String name, LocalDate dateOfBirth,
                                                   String phone, String email,
                                                   int page, int size) {
        long startedAt = System.nanoTime();

        String normalizedName = normalizeName(name);
        String normalizedPhone = normalizePhone(phone);
        String normalizedEmail = normalizeEmail(email);

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"));
        Page<User> userPage = userRepository.findAll(
                buildSpecification(normalizedName, dateOfBirth, normalizedPhone, normalizedEmail),
                pageable);

        List<Long> userIds = userPage.getContent().stream()
                .map(User::getId)
                .collect(Collectors.toList());
        Map<Long, List<EmailData>> emailsByUser = loadEmails(userIds);
        Map<Long, List<PhoneData>> phonesByUser = loadPhones(userIds);

        List<PublicUserResponse> content = userPage.getContent().stream()
                .map(user -> userMapper.toPublic(
                        user,
                        emailsByUser.getOrDefault(user.getId(), Collections.emptyList()),
                        phonesByUser.getOrDefault(user.getId(), Collections.emptyList())))
                .collect(Collectors.toList());

        PageResponse<PublicUserResponse> response = PageResponse.<PublicUserResponse>builder()
                .content(content)
                .page(userPage.getNumber())
                .size(userPage.getSize())
                .totalElements(userPage.getTotalElements())
                .totalPages(userPage.getTotalPages())
                .first(userPage.isFirst())
                .last(userPage.isLast())
                .build();

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        databaseQueries.increment();
        queryTimer.record(durationMs, TimeUnit.MILLISECONDS);
        resultSizes.record(content.size());
        log.info("Поиск пользователей page={} size={} filters[name={} dateOfBirth={} phone={} email={}] "
                        + "results={} total={} durationMs={}",
                page, size, normalizedName != null, dateOfBirth != null,
                normalizedPhone != null, normalizedEmail != null,
                content.size(), userPage.getTotalElements(), durationMs);

        return response;
    }

    /**
     * Устойчивый ключ кэша, покрывающий все фильтры и поля пагинации.
     *
     * <p>Каждое текстовое поле снабжается префиксом длины, чтобы литерал
     * {@code |} в имени, email или телефоне не мог совпасть с другой
     * комбинацией фильтров.</p>
     */
    public static String searchCacheKey(String name, LocalDate dateOfBirth, String phone,
                                        String email, int page, int size) {
        return String.join("|",
                encodeKeyPart(name),
                encodeKeyPart(dateOfBirth == null ? null : dateOfBirth.toString()),
                encodeKeyPart(phone),
                encodeKeyPart(email),
                Integer.toString(page),
                Integer.toString(size));
    }

    private static String encodeKeyPart(String value) {
        return value == null ? "-" : value.length() + ":" + value;
    }

    private static Specification<User> buildSpecification(String name, LocalDate dateOfBirth,
                                                          String phone, String email) {
        Specification<User> specification = null;
        if (name != null) {
            specification = Specification.where(UserSearchSpecifications.nameStartsWith(name));
        }
        if (dateOfBirth != null) {
            specification = and(specification,
                    UserSearchSpecifications.dateOfBirthAfter(dateOfBirth));
        }
        if (phone != null) {
            specification = and(specification, UserSearchSpecifications.hasPhone(phone));
        }
        if (email != null) {
            specification = and(specification, UserSearchSpecifications.hasEmail(email));
        }
        return specification;
    }

    private static Specification<User> and(Specification<User> current,
                                           Specification<User> next) {
        return current == null ? Specification.where(next) : current.and(next);
    }

    private static String normalizeName(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidSearchFilterException("name", "Name filter must not be blank");
        }
        return trimmed;
    }

    private static String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }
        try {
            String normalized = ContactNormalizer.normalizePhone(phone);
            if (normalized == null) {
                throw new InvalidSearchFilterException("phone", "Phone filter must not be blank");
            }
            return normalized;
        } catch (IllegalArgumentException ex) {
            throw new InvalidSearchFilterException("phone",
                    "Phone must be +7XXXXXXXXXX, 8XXXXXXXXXX or 7XXXXXXXXXX");
        }
    }

    private static String normalizeEmail(String email) {
        if (email == null) {
            return null;
        }
        String normalized = ContactNormalizer.normalizeEmail(email);
        if (normalized == null) {
            throw new InvalidSearchFilterException("email", "Email filter must not be blank");
        }
        return normalized;
    }

    private Map<Long, List<EmailData>> loadEmails(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return emailDataRepository.findByUserIdIn(userIds).stream()
                .sorted(Comparator.comparing(EmailData::getId))
                .collect(Collectors.groupingBy(EmailData::getUserId));
    }

    private Map<Long, List<PhoneData>> loadPhones(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return phoneDataRepository.findByUserIdIn(userIds).stream()
                .sorted(Comparator.comparing(PhoneData::getId))
                .collect(Collectors.groupingBy(PhoneData::getUserId));
    }
}
