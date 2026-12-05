package com.rakire.repository;

import com.rakire.domain.live.LiveBan;
import com.rakire.domain.live.LiveBanId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LiveBanRepository extends JpaRepository<LiveBan, LiveBanId> {
}
