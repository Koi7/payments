package com.example.banking.dao.repository;

import com.example.banking.dao.entity.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransferRepository extends JpaRepository<Transfer, Long> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtextextended(:key, 0))) "
            + "as acquired", nativeQuery = true)
    Integer lockIdempotencyKey(@Param("key") String key);

    List<Transfer> findByFromUserIdOrderByIdAsc(Long fromUserId);

    long countByFromUserId(Long fromUserId);
}
