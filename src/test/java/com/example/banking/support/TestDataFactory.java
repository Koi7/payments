package com.example.banking.support;

import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.Transfer;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.dao.repository.TransferRepository;
import com.example.banking.dao.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Создаёт изолированных пользователей, счета, контакты и переводы для
 * интеграционных тестов. Значения уникальны в пределах тестовой JVM, поэтому
 * тесты не зависят от seed-строк.
 */
@Component
public class TestDataFactory {

    private static final AtomicLong SEQUENCE = new AtomicLong();

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final EmailDataRepository emailDataRepository;
    private final PhoneDataRepository phoneDataRepository;
    private final TransferRepository transferRepository;

    public TestDataFactory(UserRepository userRepository,
                           AccountRepository accountRepository,
                           EmailDataRepository emailDataRepository,
                           PhoneDataRepository phoneDataRepository,
                           TransferRepository transferRepository) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.emailDataRepository = emailDataRepository;
        this.phoneDataRepository = phoneDataRepository;
        this.transferRepository = transferRepository;
    }

    public User createUser() {
        return createUser("Test User", LocalDate.of(1990, 1, 1));
    }

    public User createUser(String name, LocalDate dateOfBirth) {
        User user = createUserWithoutAccount(name, dateOfBirth);
        createAccount(user.getId(), new BigDecimal("1000.00"), new BigDecimal("1000.00"));
        return user;
    }

    public User createUserWithAccount() {
        return createUser();
    }

    public User createUserWithAccount(String name, LocalDate dateOfBirth, BigDecimal balance) {
        User user = createUserWithoutAccount(name, dateOfBirth);
        createAccount(user.getId(), balance, balance);
        return user;
    }

    public User createUserWithoutAccount(String name, LocalDate dateOfBirth) {
        long sequence = SEQUENCE.incrementAndGet();
        User user = new User();
        user.setName(name);
        user.setDateOfBirth(dateOfBirth);
        user.setPasswordHash("$2a$10$Hug24huN6MBcyc0jRNhmMOHpOF1Bk3lTyU7z6TA33fx6iUOfm5QFu");
        user = userRepository.saveAndFlush(user);

        addEmail(user.getId(), uniqueEmail(sequence));
        addPhone(user.getId(), uniquePhone(sequence));
        return user;
    }

    public Account createAccount(Long userId, BigDecimal balance, BigDecimal initialDeposit) {
        Account account = new Account();
        account.setUserId(userId);
        account.setBalance(balance);
        account.setInitialDeposit(initialDeposit);
        return accountRepository.saveAndFlush(account);
    }

    public EmailData addEmail(Long userId, String email) {
        EmailData data = new EmailData();
        data.setUserId(userId);
        data.setEmail(email);
        return emailDataRepository.saveAndFlush(data);
    }

    public PhoneData addPhone(Long userId, String phone) {
        PhoneData data = new PhoneData();
        data.setUserId(userId);
        data.setPhone(phone);
        return phoneDataRepository.saveAndFlush(data);
    }

    public Transfer createTransfer(Long fromUserId, Long toUserId, BigDecimal amount,
                                   String idempotencyKey) {
        Transfer transfer = new Transfer();
        transfer.setFromUserId(fromUserId);
        transfer.setToUserId(toUserId);
        transfer.setAmount(amount);
        transfer.setIdempotencyKey(idempotencyKey);
        return transferRepository.saveAndFlush(transfer);
    }

    public String uniqueEmail() {
        return uniqueEmail(SEQUENCE.incrementAndGet());
    }

    public String uniquePhone() {
        return uniquePhone(SEQUENCE.incrementAndGet());
    }

    private String uniqueEmail(long sequence) {
        return "test-" + sequence + "-" + UUID.randomUUID().toString().substring(0, 8)
                + "@example.com";
    }

    private String uniquePhone(long sequence) {
        return "79" + String.format("%09d", Math.floorMod(sequence, 1_000_000_000L));
    }
}
