package com.rakire.domain.transcription;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Travail de transcription en attente.
 *
 * <p>Son cycle de vie est distinct de celui de la vidéo : une vidéo est publiée même si sa
 * transcription échoue, et l'échec ne doit rien remettre en cause.
 */
@Entity
@Table(name = "transcription_jobs")
@Getter @Setter @NoArgsConstructor
public class TranscriptionJob {

    @Id
    @Column(name = "video_id")
    private UUID videoId;

    @Column(nullable = false, length = 10)
    private String language;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds = 0;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt = Instant.now();

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "done_at")
    private Instant doneAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public TranscriptionJob(UUID videoId, String language, int durationSeconds) {
        this.videoId = videoId;
        this.language = language;
        this.durationSeconds = durationSeconds;
    }

    public void reussi(Instant maintenant) {
        this.doneAt = maintenant;
        this.lastError = null;
    }

    /**
     * Enregistre un échec et repousse la prochaine tentative.
     *
     * <p>Recul progressif : une panne du fournisseur ne doit pas se traduire par un
     * martèlement qui aggrave la situation et gonfle la facture.
     */
    public void echoue(String motif, Instant maintenant, Duration reculDeBase, int maxTentatives) {
        this.attempts++;
        this.lastError = motif == null ? null : motif.substring(0, Math.min(motif.length(), 500));
        if (attempts >= maxTentatives) {
            // Abandon : marqué terminé pour ne pas être repris indéfiniment.
            this.doneAt = maintenant;
        } else {
            this.nextAttemptAt = maintenant.plus(reculDeBase.multipliedBy(1L << (attempts - 1)));
        }
    }

    public boolean abandonne(int maxTentatives) {
        return doneAt != null && attempts >= maxTentatives;
    }
}
