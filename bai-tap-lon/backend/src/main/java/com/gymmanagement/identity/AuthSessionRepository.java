package com.gymmanagement.identity;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AuthSessionRepository extends JpaRepository<AuthSession, Long> {

    @Query("""
        select session from AuthSession session join fetch session.account account
        where session.tokenIdHash = :tokenIdHash and account.id = :userId
        and session.revokedAt is null and session.expiresAt > :now
        """)
    Optional<AuthSession> findActive(long userId, String tokenIdHash, Instant now);

    @Modifying
    @Query("""
        update AuthSession session set session.revokedAt = :now
        where session.account.id = :userId and session.tokenIdHash = :tokenIdHash
        and session.revokedAt is null
        """)
    int revoke(long userId, String tokenIdHash, Instant now);

    @Modifying
    @Query("""
        update AuthSession session set session.revokedAt = :now
        where session.account.id = :userId and session.revokedAt is null
        """)
    int revokeAll(long userId, Instant now);
}
