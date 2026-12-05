-- =====================================================================
-- V5 : interactions (likes de commentaires) et partitions des visionnages
-- =====================================================================

-- ---------------------------------------------------------------------
-- Likes de commentaires
--
-- V1 crée « likes » pour les vidéos, mais rien pour les commentaires : seule la
-- colonne comments.like_count existe. Sans table, « likeComment » ne pourrait
-- qu'incrémenter un compteur, donc autant de fois que l'utilisateur appuie.
-- ---------------------------------------------------------------------
CREATE TABLE comment_likes (
    comment_id  UUID NOT NULL REFERENCES comments(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (comment_id, user_id)
);
-- « Ai-je aimé ces commentaires ? » sur une page entière : une requête, pas une par ligne.
CREATE INDEX idx_comment_likes_user ON comment_likes (user_id, comment_id);

-- Pagination par curseur des commentaires : (created_at, id) est l'ordre de tri.
CREATE INDEX idx_comments_video_cursor ON comments (video_id, created_at DESC, id DESC)
    WHERE parent_id IS NULL;
CREATE INDEX idx_comments_replies_cursor ON comments (parent_id, created_at ASC, id ASC)
    WHERE parent_id IS NOT NULL;

-- ---------------------------------------------------------------------
-- Partitions de view_events (R7)
--
-- V1 ne créait que la partition d'octobre 2026 et la partition par défaut. Tout ce
-- qui tombe hors d'octobre atterrit donc dans DEFAULT, ce qui annule le bénéfice du
-- partitionnement — et surtout empêche de créer ensuite la partition du mois
-- concerné, PostgreSQL refusant d'attacher une partition dont les lignes sont déjà
-- dans la partition par défaut.
--
-- Le bloc ci-dessous déplace donc les lignes avant de créer chaque partition. En
-- pratique il n'y en a aucune — recordViews n'existait pas — mais la migration doit
-- rester correcte là où il y en aurait.
-- ---------------------------------------------------------------------
DO $$
DECLARE
    mois       DATE;
    nom        TEXT;
    deplacees  BIGINT;
BEGIN
    FOREACH mois IN ARRAY ARRAY['2026-09-01', '2026-11-01', '2026-12-01',
                                '2027-01-01', '2027-02-01', '2027-03-01']::DATE[]
    LOOP
        nom := 'view_events_' || to_char(mois, 'YYYY_MM');

        CREATE TEMP TABLE view_events_a_deplacer ON COMMIT DROP AS
            SELECT * FROM view_events_default
            WHERE created_at >= mois AND created_at < mois + INTERVAL '1 month';

        GET DIAGNOSTICS deplacees = ROW_COUNT;

        IF deplacees > 0 THEN
            DELETE FROM view_events_default
            WHERE created_at >= mois AND created_at < mois + INTERVAL '1 month';
            RAISE NOTICE 'Partition % : % ligne(s) reprises depuis DEFAULT', nom, deplacees;
        END IF;

        EXECUTE format(
            'CREATE TABLE %I PARTITION OF view_events FOR VALUES FROM (%L) TO (%L)',
            nom, mois, mois + INTERVAL '1 month');

        IF deplacees > 0 THEN
            INSERT INTO view_events SELECT * FROM view_events_a_deplacer;
        END IF;

        DROP TABLE view_events_a_deplacer;
    END LOOP;
END $$;
