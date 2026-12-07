package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.ActionTokenType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
