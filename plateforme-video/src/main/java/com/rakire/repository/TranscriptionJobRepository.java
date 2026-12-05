package com.rakire.repository;

import com.rakire.domain.transcription.TranscriptionJob;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TranscriptionJobRepository extends JpaRepository<TranscriptionJob, UUID> {

    /** Travaux à reprendre : non terminés et dont l'heure est venue. */
    @Query("""
           select j from TranscriptionJob j
           where j.doneAt is null and j.nextAttemptAt <= :maintenant
           order by j.nextAttemptAt asc
           """)
    List<TranscriptionJob> aReprendre(@Param("maintenant") Instant maintenant, Pageable page);
}
