-- Signal des directs (R33).
--
-- Le serveur de diffusion prévient quand le flux de l'hôte arrive et quand il se perd.
-- Un signal perdu n'arrête pas le direct sur-le-champ — un réseau mobile coupe souvent
-- quelques secondes, et l'application de l'hôte se reconnecte — mais seulement au-delà
-- d'un délai de grâce (app.live.signal-grace). Nulle tant que le signal passe.
ALTER TABLE live_streams ADD COLUMN signal_lost_at TIMESTAMPTZ;

-- La liste des directs en cours ne montre que ceux dont la vidéo circule : un direct
-- ouvert dont l'hôte n'a encore rien envoyé n'a rien à montrer.
DROP INDEX idx_lives_now;
CREATE INDEX idx_lives_now ON live_streams (started_at DESC, id DESC)
    WHERE status = 'LIVE' AND playback_key IS NOT NULL;
