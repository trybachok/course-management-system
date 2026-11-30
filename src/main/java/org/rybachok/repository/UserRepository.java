package org.rybachok.repository;

import org.rybachok.entity.User;
import org.rybachok.entity.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String normalizedEmail);

    boolean existsByEmail(String normalizedEmail);

    List<User> findByName(String name);

    List<User> findByRole(UserRole role);
}
