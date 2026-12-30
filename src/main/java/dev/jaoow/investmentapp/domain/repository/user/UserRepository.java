package dev.jaoow.investmentapp.domain.repository.user;

import dev.jaoow.investmentapp.domain.entity.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    @Modifying
    @Query(value = "delete from users_roles where user_id = :id", nativeQuery = true)
    int deleteRoleAssignments(@Param("id") Long id);

    @Modifying
    @Query("delete from User u where u.id = :id")
    int deleteAccountRecord(@Param("id") Long id);

    boolean existsByEmail(String email);

}
