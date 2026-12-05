package com.rakire.repository;

import com.rakire.domain.monetization.GiftSend;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GiftSendRepository extends JpaRepository<GiftSend, UUID> {
}
