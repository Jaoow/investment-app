package dev.jaoow.investmentapp.domain.repository.user;

import dev.jaoow.investmentapp.domain.entity.user.PasswordResetChallenge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetChallengeRepository extends JpaRepository<PasswordResetChallenge, UUID> {
    @Query("select challenge.user.id from PasswordResetChallenge challenge where challenge.tokenHash = :hash")
    Optional<Long> findUserIdByTokenHash(@Param("hash") String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select challenge from PasswordResetChallenge challenge where challenge.tokenHash = :hash")
    Optional<PasswordResetChallenge> findByTokenHashForUpdate(@Param("hash") String hash);

    @Modifying
    @Query("delete from PasswordResetChallenge challenge where challenge.user.id = :userId")
    int deleteForUser(@Param("userId") Long userId);

    @Modifying
    @Query("delete from PasswordResetChallenge challenge where challenge.expiresAt <= :now or challenge.consumedAt is not null")
    int deleteInactive(@Param("now") Instant now);
}