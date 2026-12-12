package com.Author.Fitness.User;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity,Long> {
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    Optional<UserEntity> findByUsername(String username);
    Optional<UserEntity> findByEmailAndEmailVerifiedFalse(String email);
    Optional<UserEntity> findByEmailAndEmailVerifiedTrue(String email);
}
