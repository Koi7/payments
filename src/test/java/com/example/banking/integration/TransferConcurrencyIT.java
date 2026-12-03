package com.example.banking.integration;

import com.example.banking.dao.entity.Account;
import com.example.banking.dao.entity.User;
import com.example.banking.dao.repository.AccountRepository;
import com.example.banking.dao.repository.TransferRepository;
import com.example.banking.support.AbstractIntegrationTest;
import com.example.banking.support.TestDataFactory;
import com.example.banking.support.TestTokenFactory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TransferConcurrencyIT extends AbstractIntegrationTest {

    private static final int THREADS = 20;
    private static final int TRANSFERS = 200;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private TestDataFactory dataFactory;

    @Autowired
    private TestTokenFactory tokenFactory;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void twoHundredParallelTransfersConserveTotalBalanceAndNeverGoNegative() throws Exception {
        List<User> senders = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            senders.add(dataFactory.createUserWithAccount(
                    "Concurrency Sender " + i, LocalDate.of(1990, 1, 1),
                    new BigDecimal("1000.00")));
        }
        User hub = dataFactory.createUserWithAccount(
                "Concurrency Hub", LocalDate.of(1990, 1, 1), new BigDecimal("1000.00"));

        Set<Long> userIds = new HashSet<>();
        senders.forEach(sender -> userIds.add(sender.getId()));
        userIds.add(hub.getId());

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        List<Future<ResponseEntity<String>>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < TRANSFERS; i++) {
                User from;
                User to;
                if (i % 2 == 0) {
                    from = senders.get(i % senders.size());
                    to = hub;
                } else {
                    from = hub;
                    to = senders.get(i % senders.size());
                }
                String token = tokenFactory.tokenFor(from.getId());
                Long toUserId = to.getId();
                futures.add(executor.submit((Callable<ResponseEntity<String>>) () -> {
                    start.await(30, TimeUnit.SECONDS);
                    return postTransfer(token, toUserId, "1.00");
                }));
            }
            start.countDown();

            List<ResponseEntity<String>> responses = new ArrayList<>();
            for (Future<ResponseEntity<String>> future : futures) {
                responses.add(future.get(60, TimeUnit.SECONDS));
            }

            assertThat(responses).hasSize(TRANSFERS);
            assertThat(responses).allSatisfy(response ->
                    assertThat(response.getStatusCodeValue())
                            .as("body: %s", response.getBody())
                            .isEqualTo(201));

            List<Account> accounts = accountRepository.findAll().stream()
                    .filter(account -> userIds.contains(account.getUserId()))
                    .collect(java.util.stream.Collectors.toList());
            assertThat(accounts).hasSize(11);
            assertThat(accounts).allMatch(account -> account.getBalance().signum() >= 0);
            BigDecimal total = accounts.stream()
                    .map(Account::getBalance)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(total).isEqualByComparingTo(new BigDecimal("11000.00"));

            long auditRows = transferRepository.findAll().stream()
                    .filter(transfer -> userIds.contains(transfer.getFromUserId()))
                    .count();
            assertThat(auditRows).isEqualTo(TRANSFERS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentSameKeyPairYieldsOneCreatedAndOneReplay() throws Exception {
        User sender = dataFactory.createUserWithAccount(
                "Same Key Sender", LocalDate.of(1990, 1, 1), new BigDecimal("1000.00"));
        User recipient = dataFactory.createUserWithAccount(
                "Same Key Recipient", LocalDate.of(1990, 1, 1), new BigDecimal("0.00"));
        String token = tokenFactory.tokenFor(sender.getId());
        String key = "same-key-" + UUID.randomUUID();

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<ResponseEntity<String>>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit((Callable<ResponseEntity<String>>) () -> {
                    start.await(30, TimeUnit.SECONDS);
                    return postTransfer(token, recipient.getId(), "100.00", key);
                }));
            }
            start.countDown();

            List<ResponseEntity<String>> responses = new ArrayList<>();
            for (Future<ResponseEntity<String>> future : futures) {
                responses.add(future.get(60, TimeUnit.SECONDS));
            }

            Set<Integer> statuses = new HashSet<>();
            Set<Long> ids = new HashSet<>();
            List<Boolean> replayedFlags = new ArrayList<>();
            for (ResponseEntity<String> response : responses) {
                statuses.add(response.getStatusCodeValue());
                JsonNode body = objectMapper.readTree(response.getBody());
                ids.add(body.get("id").asLong());
                replayedFlags.add(body.get("replayed").asBoolean());
            }

            assertThat(statuses).containsExactlyInAnyOrder(201, 200);
            assertThat(ids).hasSize(1);
            assertThat(replayedFlags).containsExactlyInAnyOrder(false, true);

            assertThat(accountRepository.findByUserId(sender.getId()).orElseThrow().getBalance())
                    .isEqualByComparingTo(new BigDecimal("900.00"));
            assertThat(accountRepository.findByUserId(recipient.getId()).orElseThrow().getBalance())
                    .isEqualByComparingTo(new BigDecimal("100.00"));
            assertThat(transferRepository.findByIdempotencyKey(key)).isPresent();
            assertThat(transferRepository.findByFromUserIdOrderByIdAsc(sender.getId())).hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private ResponseEntity<String> postTransfer(String token, Long toUserId, String amount) {
        return postTransfer(token, toUserId, amount, null);
    }

    private ResponseEntity<String> postTransfer(String token, Long toUserId, String amount,
                                                String key) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (key != null) {
            headers.set("Idempotency-Key", key);
        }
        Map<String, Object> body = Map.of(
                "toUserId", toUserId,
                "amount", new BigDecimal(amount));
        return restTemplate.exchange(
                "/api/v1/transfers", HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
    }
}
