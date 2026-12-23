package com.finbooks.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    /** email must be normalized (lower case), as stored. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
