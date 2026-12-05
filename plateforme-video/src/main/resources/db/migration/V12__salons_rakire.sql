-- Salons rakiré : un direct à deux hôtes, un de chaque côté d'une alliance, et un
-- modérateur de la plateforme. Vidéo et son en temps réel par LiveKit.
--
-- R46 : le salon enregistre QUI propose et QUI est invité, jamais de quel côté de
-- l'alliance chacun se tient. Le côté des hôtes, comme celui des spectateurs, est choisi
-- en entrant et ne vit qu'en mémoire, le temps du salon. Aucune colonne ne doit jamais
-- le recevoir (règle 4.1).

CREATE TYPE rakire_room_status AS ENUM (
    'PROPOSED',   -- proposé, en attente du consentement de l'invité
    'ACCEPTED',   -- accepté par les deux hôtes, en attente d'un modérateur ou de l'heure
    'LIVE',       -- ouvert au public par le modérateur
    'ENDED',      -- clos
    'DECLINED',   -- refusé par l'invité
    'EXPIRED',    -- invitation restée sans réponse : le silence ne vaut jamais accord
    'CANCELLED'   -- annulé par son auteur, ou par la suspension de l'alliance
);

CREATE TABLE rakire_rooms (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    alliance_id            INTEGER NOT NULL REFERENCES rakire_alliances(id),
    proposer_id            UUID NOT NULL REFERENCES users(id),
    invitee_id             UUID NOT NULL REFERENCES users(id),
    moderator_id           UUID REFERENCES users(id),
    title                  VARCHAR(150),
    status                 rakire_room_status NOT NULL DEFAULT 'PROPOSED',
    scheduled_at           TIMESTAMPTZ NOT NULL,
    invitation_expires_at  TIMESTAMPTZ NOT NULL,
    started_at             TIMESTAMPTZ,
    ended_at               TIMESTAMPTZ,
    peak_viewers           INTEGER NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT rakire_rooms_two_hosts CHECK (proposer_id <> invitee_id)
);

-- Salons à venir et en cours, dans l'ordre de leur horaire.
CREATE INDEX idx_rakire_rooms_agenda ON rakire_rooms (scheduled_at, id)
    WHERE status IN ('ACCEPTED', 'LIVE');
-- La file des modérateurs : salons acceptés qui n'en ont pas encore.
CREATE INDEX idx_rakire_rooms_sans_moderateur ON rakire_rooms (scheduled_at, id)
    WHERE status = 'ACCEPTED' AND moderator_id IS NULL;
-- Les invitations d'une personne, et le « une seule en attente à la fois ».
CREATE INDEX idx_rakire_rooms_invitee ON rakire_rooms (invitee_id, status);
CREATE INDEX idx_rakire_rooms_alliance ON rakire_rooms (alliance_id, status);

ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'ROOM_INVITE';
ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'ROOM_ACCEPTED';
-- Message neutre, comme pour un duel retiré : ni motif, ni nom de groupe.
ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'ROOM_WITHDRAWN';
ALTER TYPE target_type ADD VALUE IF NOT EXISTS 'ROOM';
