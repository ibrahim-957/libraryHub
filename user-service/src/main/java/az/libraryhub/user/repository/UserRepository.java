package az.libraryhub.user.repository;

import az.libraryhub.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    Page<User> findAllByActive(boolean active, Pageable pageable);

    @Query("SELECT u FROM User u " +
            "WHERE u.active = true " +
            "AND (u.lastLoginAt IS NULL OR u.lastLoginAt <= :cutoff) " +
            "AND u.createdAt <= :cutoff")
    List<User> findInactiveUsersSince(LocalDateTime cutoff);

    @Query("SELECT u FROM User u " +
            "WHERE u.role = Role.ADMIN")
    List<User> findAllAdmins();
}
