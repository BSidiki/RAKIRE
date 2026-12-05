-- Gouvernance du catalogue des alliances rakiré.
--
-- Le catalogue est une donnée culturelle, pas technique : il est établi et tenu par des
-- modérateurs locaux qui en connaissent les codes (règle 4.6). Cette migration lui donne
-- ce qui manquait pour être gouverné — la provenance, la trace des décisions, et une file
-- où la communauté peut proposer sans rien publier.
--
-- RAPPEL : aucune appartenance n'est stockée sur un utilisateur, ici pas plus qu'ailleurs.
-- Les groupes forment un catalogue de noms ; personne n'y est rattaché.

-- Nature d'un groupe : la parenté à plaisanterie ne lie pas que des ethnies. Elle lie
-- aussi des patronymes et des localités, et les confondre appauvrirait le catalogue.
CREATE TYPE rakire_group_type AS ENUM ('ETHNIE', 'PATRONYME', 'LOCALITE');

ALTER TABLE rakire_groups
    ADD COLUMN type rakire_group_type NOT NULL DEFAULT 'ETHNIE';

ALTER TABLE rakire_alliances
    -- D'où vient cette alliance : oralité recueillie, travaux cités, attestation locale.
    -- Sans provenance, une alliance n'est qu'une affirmation.
    ADD COLUMN sources          TEXT,
    -- Ce que l'alliance NE couvre PAS. Public : un utilisateur doit savoir où s'arrête la
    -- taquinerie avant de publier, pas après avoir été signalé.
    ADD COLUMN forbidden_topics TEXT,
    -- ON DELETE SET NULL : un modérateur qui quitte la plateforme n'efface pas la trace
    -- de sa validation, et la date reste.
    ADD COLUMN validated_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN validated_at     TIMESTAMPTZ,
    ADD COLUMN suspended_reason TEXT;

-- Une alliance naît inactive et le reste jusqu'à validation explicite.
ALTER TABLE rakire_alliances ALTER COLUMN active SET DEFAULT FALSE;

-- Duel masqué : retiré des listes sans être effacé, pour qu'une décision contestée reste
-- réexaminable sur pièces.
ALTER TABLE rakire_duels ADD COLUMN hidden_at TIMESTAMPTZ;
CREATE INDEX idx_duels_active_visible ON rakire_duels (voting_ends_at)
    WHERE status = 'ACTIVE' AND hidden_at IS NULL;

-- Journal des décisions : qui, quand, quoi, pourquoi. En ajout seul, comme le grand livre :
-- on ne réécrit pas l'historique d'une décision culturelle.
CREATE TYPE alliance_event_action AS ENUM ('CREATED', 'ACTIVATED', 'SUSPENDED', 'UPDATED');

CREATE TABLE rakire_alliance_events (
    id           BIGSERIAL PRIMARY KEY,
    alliance_id  INTEGER NOT NULL REFERENCES rakire_alliances(id) ON DELETE CASCADE,
    actor_id     UUID REFERENCES users(id) ON DELETE SET NULL,
    action       alliance_event_action NOT NULL,
    reason       TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_alliance_events ON rakire_alliance_events (alliance_id, created_at DESC);

-- Propositions de la communauté. Les groupes cités n'existent pas forcément dans le
-- catalogue : on garde donc des NOMS en texte, pas des clés étrangères.
--
-- Une proposition n'est jamais publiée automatiquement : l'accepter ne crée rien, elle
-- devient seulement « retenue », et un modérateur crée ensuite l'alliance à la main.
CREATE TYPE suggestion_status AS ENUM ('PENDING', 'ACCEPTED', 'REJECTED');

CREATE TABLE rakire_alliance_suggestions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Visible du seul comité. Proposer une alliance n'est pas en déclarer l'appartenance,
    -- mais l'exposer laisserait deviner ce que la règle 4.1 protège (voir R43).
    suggested_by  UUID REFERENCES users(id) ON DELETE SET NULL,
    group_a_name  VARCHAR(60) NOT NULL,
    group_b_name  VARCHAR(60) NOT NULL,
    description   VARCHAR(300),
    sources       TEXT,
    status        suggestion_status NOT NULL DEFAULT 'PENDING',
    reviewed_by   UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at   TIMESTAMPTZ,
    review_note   TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (group_a_name <> group_b_name)
);
CREATE INDEX idx_suggestions_pending ON rakire_alliance_suggestions (created_at)
    WHERE status = 'PENDING';

-- Notification neutre envoyée aux participants d'un duel retiré : elle dit qu'un duel a
-- été retiré, jamais pourquoi ni au nom de quel groupe.
ALTER TYPE notification_type ADD VALUE IF NOT EXISTS 'DUEL_WITHDRAWN';

-- Aucune donnée de départ : la liste initiale sera saisie par les modérateurs après
-- validation par le comité (R31).
