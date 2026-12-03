package com.example.banking.integration;

import com.example.banking.dao.entity.EmailData;
import com.example.banking.dao.entity.PhoneData;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.EmailDataRepository;
import com.example.banking.dao.repository.PhoneDataRepository;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchemaConstraintIT extends AbstractIntegrationTest {

    @Autowired
    private TestDataFactory data;

    @Autowired
    private EmailDataRepository emailDataRepository;

    @Autowired
    private PhoneDataRepository phoneDataRepository;

    @Test
    void accountUserIdIsUnique() {
        User user = data.createUserWithoutAccount("Unique Account User", LocalDate.of(1991, 2, 3));
        data.createAccount(user.getId(), new BigDecimal("10.00"), new BigDecimal("10.00"));

        assertViolation(() -> data.createAccount(
                user.getId(), new BigDecimal("20.00"), new BigDecimal("20.00")));
    }

    @Test
    void emailIsGloballyUnique() {
        User first = data.createUserWithoutAccount("First Email User", LocalDate.of(1992, 3, 4));
        EmailData firstEmail = emailDataRepository.findByUserIdOrderById(first.getId()).get(0);
        User second = data.createUserWithoutAccount("Second Email User", LocalDate.of(1993, 4, 5));

        assertViolation(() -> data.addEmail(second.getId(), firstEmail.getEmail()));
    }

    @Test
    void phoneIsGloballyUnique() {
        User first = data.createUserWithoutAccount("First Phone User", LocalDate.of(1994, 5, 6));
        PhoneData firstPhone = phoneDataRepository.findByUserIdOrderById(first.getId()).get(0);
        User second = data.createUserWithoutAccount("Second Phone User", LocalDate.of(1995, 6, 7));

        assertViolation(() -> data.addPhone(second.getId(), firstPhone.getPhone()));
    }

    @Test
    void balanceCannotBeNegative() {
        User user = data.createUserWithoutAccount("Negative Balance User", LocalDate.of(1996, 7, 8));

        assertViolation(() -> data.createAccount(
                user.getId(), new BigDecimal("-0.01"), new BigDecimal("10.00")));
    }

    @Test
    void initialDepositCannotBeNegative() {
        User user = data.createUserWithoutAccount("Negative Deposit User", LocalDate.of(1997, 8, 9));

        assertViolation(() -> data.createAccount(
                user.getId(), new BigDecimal("10.00"), new BigDecimal("-0.01")));
    }

    @Test
    void transferAmountMustBePositive() {
        User sender = data.createUserWithAccount();
        User recipient = data.createUserWithAccount();

        assertViolation(() -> data.createTransfer(
                sender.getId(), recipient.getId(), BigDecimal.ZERO, null));
    }

    @Test
    void transferCannotTargetTheSameUser() {
        User user = data.createUserWithAccount();

        assertViolation(() -> data.createTransfer(
                user.getId(), user.getId(), new BigDecimal("1.00"), null));
    }

    @Test
    void idempotencyKeyIsUniqueOnlyWhenPresent() {
        User sender = data.createUserWithAccount();
        User recipient = data.createUserWithAccount();
        String key = UUID.randomUUID().toString();

        assertThat(data.createTransfer(
                sender.getId(), recipient.getId(), new BigDecimal("1.00"), key).getId())
                .isNotNull();

        assertViolation(() -> data.createTransfer(
                sender.getId(), recipient.getId(), new BigDecimal("1.00"), key));

        assertThat(data.createTransfer(
                sender.getId(), recipient.getId(), new BigDecimal("1.00"), null).getId())
                .isNotNull();
        assertThat(data.createTransfer(
                sender.getId(), recipient.getId(), new BigDecimal("1.00"), null).getId())
                .isNotNull();
    }

    private static void assertViolation(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
