package dev.jaoow.investmentapp.domain.repository.user;

import dev.jaoow.investmentapp.domain.entity.user.AuthSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AuthSession session where session.id = :id")
    Optional<AuthSession> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AuthSession session where session.id = :id and session.user.id = :userId")
    Optional<AuthSession> findOwnedByIdForUpdate(@Param("id") UUID id, @Param("userId") Long userId);

    boolean existsByIdAndRevokedAtIsNullAndExpiresAtAfter(UUID id, Instant now);

    List<AuthSession> findByUserEmailAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(String email, Instant now);

    @Modifying
    @Query("update AuthSession session set session.revokedAt = :now where session.user.id = :userId and session.revokedAt is null")
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query("delete from AuthSession session where session.revokedAt is not null or session.expiresAt <= :now")
    int deleteInactiveSessions(@Param("now") Instant now);
}
