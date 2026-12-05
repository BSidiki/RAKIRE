package com.rakire.repository;

import com.rakire.domain.auth.OtpChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {

    Optional<OtpChallenge> findFirstByPhoneOrderByCreatedAtDesc(String phone);

    Optional<OtpChallenge> findFirstByPhoneAndConsumedAtIsNullOrderByCreatedAtDesc(String phone);

    long countByPhoneAndCreatedAtAfter(String phone, Instant since);

    /** Un seul code valide à la fois par numéro. */
    @Modifying
    @Query("update OtpChallenge c set c.consumedAt = :now where c.phone = :phone and c.consumedAt is null")
    int invalidateActive(@Param("phone") String phone, @Param("now") Instant now);

    @Modifying
    @Query("delete from OtpChallenge c where c.createdAt < :before")
    int deleteCreatedBefore(@Param("before") Instant before);
}
