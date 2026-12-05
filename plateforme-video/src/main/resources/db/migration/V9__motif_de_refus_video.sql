-- Pourquoi le traitement a refusé une vidéo.
--
-- Sans ce motif, une vidéo refusée disparaissait sans un mot : son auteur ne pouvait pas
-- savoir qu'elle était trop longue, ni qu'il fallait la raccourcir pour la republier.
--
-- NULL pour toute vidéo non refusée, et pour les vidéos masquées par la modération (qui
-- partagent le statut REJECTED) : le motif ne décrit que les refus **techniques** du
-- traitement. C'est ce qui permet de montrer ces refus-là à leur auteur sans rien dévoiler
-- d'une décision de modération.
CREATE TYPE video_rejection_reason AS ENUM (
    'TOO_LONG',            -- au-delà de la durée maximale
    'NO_VIDEO_STREAM',     -- aucun flux vidéo : un fichier audio ou autre, renommé
    'UNREADABLE',          -- durée nulle ou dimensions illisibles
    'PROCESSING_FAILED'    -- le transcodage a échoué
);

ALTER TABLE videos ADD COLUMN rejection_reason video_rejection_reason;
