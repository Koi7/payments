package com.example.banking.dao.repository;

import com.example.banking.dao.entity.EmailData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmailDataRepository extends JpaRepository<EmailData, Long> {

    Optional<EmailData> findByEmail(String email);

    List<EmailData> findByUserIdOrderById(Long userId);

    List<EmailData> findByUserIdIn(Collection<Long> userIds);

    Optional<EmailData> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);
}
