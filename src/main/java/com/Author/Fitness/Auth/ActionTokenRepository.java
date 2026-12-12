package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.Author.Fitness.User.UserEntity;
import org.springframework.data.jpa.repository.Modifying;
import java.time.Instant;

import java.util.Optional;

public interface ActionTokenRepository extends JpaRepository<ActionTokenEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from ActionTokenEntity t
            where t.tokenHash = :tokenHash
              and t.type = :type
            """)
    Optional<ActionTokenEntity> findForUpdate(
            @Param("tokenHash") String tokenHash,
            @Param("type") ActionTokenType type
    );


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select u from UserEntity u
        where u.emailVerified = true
          and u.id in (
              select t.user.id from ActionTokenEntity t
              where t.tokenHash = :hash
                and t.type = :type
                and t.usedAt is null
                and t.expiresAt > :now
          )
        """)
    Optional<UserEntity> findOwnerForUpdate(
            @Param("hash") String hash,
            @Param("type") ActionTokenType type,
            @Param("now") Instant now
    );

    @Modifying(flushAutomatically = true)
    @Query("""
        update ActionTokenEntity t
        set t.usedAt = :now
        where t.user.id = :userId
          and t.type = :type
          and t.usedAt is null
        """)
    void invalidateUnused(
            @Param("userId") Long userId,
            @Param("type") ActionTokenType type,
            @Param("now") Instant now
    );


}
