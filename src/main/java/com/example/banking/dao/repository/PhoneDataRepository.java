package com.example.banking.dao.repository;

import com.example.banking.dao.entity.PhoneData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PhoneDataRepository extends JpaRepository<PhoneData, Long> {

    Optional<PhoneData> findByPhone(String phone);

    List<PhoneData> findByUserIdOrderById(Long userId);

    List<PhoneData> findByUserIdIn(Collection<Long> userIds);

    Optional<PhoneData> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);
}
