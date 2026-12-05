-- =====================================================================
-- V4 : transcription automatique des vidéos (sous-titres)
-- =====================================================================

-- File de travail de la transcription.
-- Table séparée plutôt qu'une colonne sur "videos" : la transcription a son propre
-- cycle de vie, ses tentatives et ses échecs, et une vidéo reste publiée même si sa
-- transcription échoue. Mélanger les deux états rendrait l'un dépendant de l'autre.
CREATE TABLE transcription_jobs (
    video_id        UUID PRIMARY KEY REFERENCES videos(id) ON DELETE CASCADE,
    language        VARCHAR(10) NOT NULL,
    -- Secondes d'audio à transcrire, connues après le transcodage : sert à imputer
    -- le budget avant même d'appeler le fournisseur.
    duration_seconds INTEGER    NOT NULL DEFAULT 0,
    attempts        INTEGER     NOT NULL DEFAULT 0,
    -- Prochaine tentative : recul progressif entre deux échecs.
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_error      VARCHAR(500),
    done_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Les travaux à reprendre : ceux qui ne sont pas terminés et dont l'heure est venue.
CREATE INDEX idx_transcription_pending ON transcription_jobs (next_attempt_at)
    WHERE done_at IS NULL;

-- Consommation mensuelle, en secondes d'audio envoyées au fournisseur.
-- En base et non en mémoire : un plafond mensuel qui se remettrait à zéro à chaque
-- redémarrage ne protégerait rien. Partagée entre instances, contrairement aux
-- compteurs de débit (R14).
CREATE TABLE transcription_usage (
    period        DATE   PRIMARY KEY,          -- premier jour du mois
    seconds_used  BIGINT NOT NULL DEFAULT 0 CHECK (seconds_used >= 0)
);
