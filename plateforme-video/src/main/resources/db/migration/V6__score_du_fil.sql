-- Score du fil « Pour toi », matérialisé.
--
-- Jusqu'ici le score était calculé à la volée : aucun index ne pouvait le porter, donc
-- chaque page du fil lisait toutes les vidéos publiques du mois, en calculait le score,
-- puis triait. Le coût croissait avec le catalogue et était payé à chaque page, sur la
-- requête la plus appelée de la plateforme (R24).
--
-- Le score vit désormais dans une colonne, écrite à la publication puis rafraîchie
-- périodiquement par FeedScoreJob. La décroissance temporelle est lente : quelques
-- minutes d'écart entre deux recalculs sont invisibles à la lecture.

ALTER TABLE videos ADD COLUMN feed_score     DOUBLE PRECISION NOT NULL DEFAULT 0;
ALTER TABLE videos ADD COLUMN feed_scored_at TIMESTAMPTZ;

-- L'index qui remplace le tri complet. Partiel : seules les vidéos publiées et publiques
-- entrent dans le fil, ce qui le garde petit et laisse PostgreSQL le parcourir dans
-- l'ordre exact de la requête, sans étape de tri.
--
-- id DESC en second : départage deux scores égaux de façon stable, sans quoi la
-- pagination par curseur pourrait sauter ou répéter une vidéo.
CREATE INDEX idx_videos_feed_score ON videos (feed_score DESC, id DESC)
    WHERE status = 'PUBLISHED' AND visibility = 'PUBLIC';

-- Premier calcul pour les vidéos déjà en base. Sans lui, tout le catalogue existant
-- resterait à zéro jusqu'au premier passage du job, et le fil apparaîtrait vide.
UPDATE videos
SET feed_score = (like_count * 3 + comment_count * 2 + share_count * 5 + ln(view_count + 1))
                 / power(extract(epoch FROM (now() - published_at)) / 3600 + 2, 1.5),
    feed_scored_at = now()
WHERE status = 'PUBLISHED'
  AND visibility = 'PUBLIC'
  AND published_at IS NOT NULL;
