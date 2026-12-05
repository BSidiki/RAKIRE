package com.rakire.repository;

import com.rakire.domain.rakire.RakireVote;
import com.rakire.domain.rakire.RakireVoteId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RakireVoteRepository extends JpaRepository<RakireVote, RakireVoteId> {

    /** Votes d'un spectateur parmi ces duels, pour résoudre {@code myVote} par lots (R6). */
    List<RakireVote> findByIdVoterIdAndIdDuelIdIn(UUID voterId, Collection<UUID> duelIds);
}
