package com.seoanalytics.repository.auth;

import com.seoanalytics.entity.auth.EmailVerificationCodeEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface EmailVerificationCodeRepository extends JpaRepository<EmailVerificationCodeEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select code from EmailVerificationCodeEntity code
            where code.userId = :userId and code.usedAt is null
            order by code.createdAt desc
            """)
    java.util.List<EmailVerificationCodeEntity> findUnusedForUpdate(@Param("userId") UUID userId);

    default Optional<EmailVerificationCodeEntity> findLatestUnusedForUpdate(UUID userId) {
        return findUnusedForUpdate(userId).stream().findFirst();
    }
}
