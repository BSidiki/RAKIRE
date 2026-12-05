-- =====================================================================
-- Plateforme de vidéos courtes — Schéma PostgreSQL v2
-- MVP complet : vidéos, sons, duels rakiré, lives, notifications,
-- messagerie, classements par ville, sous-titres, billetterie, monétisation
-- PostgreSQL 13+ (gen_random_uuid intégré)
-- Montants en XOF (pas de décimales) stockés en BIGINT
-- =====================================================================

-- ---------- Types énumérés ----------
CREATE TYPE user_role        AS ENUM ('USER', 'CREATOR', 'MODERATOR', 'ADMIN');
CREATE TYPE user_status      AS ENUM ('ACTIVE', 'SUSPENDED', 'BANNED', 'DELETED');
CREATE TYPE dm_policy        AS ENUM ('MUTUAL', 'FOLLOWERS', 'NOBODY');
CREATE TYPE video_status     AS ENUM ('UPLOADING', 'PROCESSING', 'PUBLISHED', 'REJECTED', 'REMOVED');
CREATE TYPE video_visibility AS ENUM ('PUBLIC', 'FOLLOWERS', 'PRIVATE');
CREATE TYPE video_quality    AS ENUM ('Q240', 'Q480', 'Q720');
CREATE TYPE remix_type       AS ENUM ('DUET', 'STITCH', 'RAKIRE_REPLY');
CREATE TYPE sound_source     AS ENUM ('ORIGINAL', 'PARTNER_ARTIST', 'LICENSED');
CREATE TYPE subtitle_source  AS ENUM ('AUTO', 'CREATOR');
CREATE TYPE content_status   AS ENUM ('VISIBLE', 'HIDDEN', 'REMOVED');
CREATE TYPE target_type      AS ENUM ('VIDEO', 'COMMENT', 'USER', 'SOUND', 'LIVE', 'MESSAGE', 'EVENT', 'DUEL');
CREATE TYPE report_reason    AS ENUM ('SPAM', 'HARASSMENT', 'HATE', 'NUDITY', 'VIOLENCE', 'SCAM', 'CHILD_SAFETY', 'COPYRIGHT', 'OTHER');
CREATE TYPE report_status    AS ENUM ('PENDING', 'REVIEWED_ACTION', 'REVIEWED_NO_ACTION');
CREATE TYPE moderation_decision AS ENUM ('ALLOW', 'REVIEW', 'BLOCK');
CREATE TYPE duel_status      AS ENUM ('PENDING', 'DECLINED', 'EXPIRED', 'ACTIVE', 'FINISHED', 'CANCELLED');
CREATE TYPE live_status      AS ENUM ('SCHEDULED', 'LIVE', 'ENDED', 'TERMINATED');
CREATE TYPE message_kind     AS ENUM ('TEXT', 'VIDEO_SHARE', 'IMAGE', 'VOICE');
CREATE TYPE notification_type AS ENUM ('NEW_FOLLOWER', 'LIKE', 'COMMENT', 'REPLY', 'MENTION', 'GIFT',
                                       'LIVE_STARTED', 'DUEL_INVITE', 'DUEL_ACCEPTED', 'DUEL_RESULT',
                                       'MESSAGE', 'EVENT', 'RANKING', 'SYSTEM');
CREATE TYPE device_platform  AS ENUM ('ANDROID', 'IOS', 'WEB');
CREATE TYPE ranking_scope    AS ENUM ('CITY', 'COUNTRY');
CREATE TYPE ranking_period   AS ENUM ('WEEK', 'MONTH');
CREATE TYPE event_status     AS ENUM ('DRAFT', 'PUBLISHED', 'CANCELLED', 'ENDED');
CREATE TYPE ticket_status    AS ENUM ('VALID', 'USED', 'REFUNDED', 'CANCELLED');
CREATE TYPE payment_purpose  AS ENUM ('COINS', 'TICKET');
CREATE TYPE payment_status   AS ENUM ('PENDING', 'SUCCESS', 'FAILED', 'CANCELLED');
CREATE TYPE payout_status    AS ENUM ('REQUESTED', 'PROCESSING', 'PAID', 'FAILED', 'REJECTED');
CREATE TYPE ledger_kind      AS ENUM ('COIN_PURCHASE', 'GIFT_SENT', 'GIFT_RECEIVED', 'TICKET_PURCHASE',
                                      'TICKET_SALE', 'PAYOUT', 'REFUND', 'ADJUSTMENT');
CREATE TYPE gift_category    AS ENUM ('STANDARD', 'RAKIRE');

-- =====================================================================
-- 1. VILLES (classements locaux)
-- =====================================================================
CREATE TABLE cities (
    id            SERIAL PRIMARY KEY,
    name          VARCHAR(80) NOT NULL,
    country_code  CHAR(2)     NOT NULL,                  -- ISO 3166 (BF, CI, ML...)
    UNIQUE (name, country_code)
);

-- =====================================================================
-- 2. UTILISATEURS & RELATIONS
-- =====================================================================
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone           VARCHAR(20)  NOT NULL UNIQUE,        -- format E.164 (+226...)
    username        VARCHAR(30)  NOT NULL UNIQUE,
    display_name    VARCHAR(60)  NOT NULL,
    bio             VARCHAR(300),
    avatar_key      VARCHAR(255),                        -- clé dans le stockage objet
    birth_date      DATE         NOT NULL,               -- contrôle d'âge (messagerie, lives, paiements)
    country_code    CHAR(2)      NOT NULL,
    city_id         INTEGER REFERENCES cities(id),       -- facultatif, sert aux classements
    language        VARCHAR(10)  NOT NULL DEFAULT 'fr',
    role            user_role    NOT NULL DEFAULT 'USER',
    status          user_status  NOT NULL DEFAULT 'ACTIVE',
    dm_policy       dm_policy    NOT NULL DEFAULT 'MUTUAL',
    live_enabled    BOOLEAN      NOT NULL DEFAULT FALSE, -- ouverture progressive des lives
    data_saver      BOOLEAN      NOT NULL DEFAULT FALSE,
    follower_count  INTEGER      NOT NULL DEFAULT 0,
    following_count INTEGER      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_users_city ON users (city_id);

CREATE TABLE follows (
    follower_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    followee_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (follower_id, followee_id),
    CHECK (follower_id <> followee_id)
);
CREATE INDEX idx_follows_followee ON follows (followee_id);

CREATE TABLE user_blocks (
    blocker_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    blocked_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id)
);

-- =====================================================================
-- 3. SONS RÉUTILISABLES
-- =====================================================================
CREATE TABLE sounds (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id      UUID REFERENCES users(id) ON DELETE SET NULL,  -- créateur ou artiste partenaire
    title         VARCHAR(120) NOT NULL,
    artist_name   VARCHAR(120),
    audio_key     VARCHAR(255) NOT NULL,
    duration_ms   INTEGER      NOT NULL,
    source        sound_source NOT NULL DEFAULT 'ORIGINAL',
    license_ref   VARCHAR(100),                          -- contrat si PARTNER_ARTIST / LICENSED
    status        content_status NOT NULL DEFAULT 'VISIBLE',
    use_count     INTEGER      NOT NULL DEFAULT 0,       -- tendances
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_sounds_trending ON sounds (use_count DESC) WHERE status = 'VISIBLE';

-- =====================================================================
-- 4. ÉVÉNEMENTS & BILLETTERIE (déclarés avant videos pour la liaison)
-- =====================================================================
CREATE TABLE events (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organizer_id  UUID NOT NULL REFERENCES users(id),
    title         VARCHAR(150) NOT NULL,
    description   TEXT,
    venue         VARCHAR(200) NOT NULL,
    city_id       INTEGER NOT NULL REFERENCES cities(id),
    cover_key     VARCHAR(255),
    starts_at     TIMESTAMPTZ NOT NULL,
    ends_at       TIMESTAMPTZ,
    status        event_status NOT NULL DEFAULT 'DRAFT',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_events_city_date ON events (city_id, starts_at) WHERE status = 'PUBLISHED';

CREATE TABLE ticket_types (
    id          SERIAL PRIMARY KEY,
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name        VARCHAR(60) NOT NULL,                    -- ex : Standard, VIP
    price_xof   BIGINT  NOT NULL CHECK (price_xof >= 0),
    quantity    INTEGER NOT NULL CHECK (quantity > 0),
    sold        INTEGER NOT NULL DEFAULT 0,
    CHECK (sold <= quantity)
);

-- =====================================================================
-- 5. VIDÉOS
-- =====================================================================
CREATE TABLE videos (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    author_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    caption          VARCHAR(500),
    language         VARCHAR(10),
    duration_ms      INTEGER,
    status           video_status     NOT NULL DEFAULT 'UPLOADING',
    visibility       video_visibility NOT NULL DEFAULT 'PUBLIC',
    original_key     VARCHAR(255) NOT NULL,
    thumbnail_key    VARCHAR(255),
    transcript       TEXT,                               -- transcription IA
    sound_id         UUID REFERENCES sounds(id) ON DELETE SET NULL,
    sound_start_ms   INTEGER NOT NULL DEFAULT 0,
    parent_video_id  UUID REFERENCES videos(id) ON DELETE SET NULL,  -- duo / stitch / réponse rakiré
    remix            remix_type,
    event_id         UUID REFERENCES events(id) ON DELETE SET NULL,  -- vidéo qui vend un événement
    city_id          INTEGER REFERENCES cities(id),      -- ville de publication (classements)
    view_count       BIGINT  NOT NULL DEFAULT 0,
    like_count       INTEGER NOT NULL DEFAULT 0,
    comment_count    INTEGER NOT NULL DEFAULT 0,
    share_count      INTEGER NOT NULL DEFAULT 0,
    gift_total_xof   BIGINT  NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at     TIMESTAMPTZ,
    CHECK ((parent_video_id IS NULL) = (remix IS NULL))
);
CREATE INDEX idx_videos_author    ON videos (author_id, created_at DESC);
CREATE INDEX idx_videos_published ON videos (published_at DESC) WHERE status = 'PUBLISHED';
CREATE INDEX idx_videos_sound     ON videos (sound_id);
CREATE INDEX idx_videos_parent    ON videos (parent_video_id);

CREATE TABLE video_renditions (
    video_id      UUID NOT NULL REFERENCES videos(id) ON DELETE CASCADE,
    quality       video_quality NOT NULL,
    playlist_key  VARCHAR(255)  NOT NULL,                -- .m3u8 (HLS)
    bitrate_kbps  INTEGER       NOT NULL,
    size_bytes    BIGINT,
    PRIMARY KEY (video_id, quality)
);

-- Sous-titres, y compris traductions automatiques (français <-> langues nationales)
CREATE TABLE video_subtitles (
    video_id    UUID NOT NULL REFERENCES videos(id) ON DELETE CASCADE,
    language    VARCHAR(10) NOT NULL,                    -- fr, mos (mooré), dyu (dioula)...
    vtt_key     VARCHAR(255) NOT NULL,
    source      subtitle_source NOT NULL DEFAULT 'AUTO',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (video_id, language)
);

CREATE TABLE hashtags (
    id   BIGSERIAL PRIMARY KEY,
    tag  VARCHAR(100) NOT NULL UNIQUE                    -- en minuscules
);

CREATE TABLE video_hashtags (
    video_id    UUID   NOT NULL REFERENCES videos(id) ON DELETE CASCADE,
    hashtag_id  BIGINT NOT NULL REFERENCES hashtags(id) ON DELETE CASCADE,
    PRIMARY KEY (video_id, hashtag_id)
);
CREATE INDEX idx_video_hashtags_tag ON video_hashtags (hashtag_id);

-- =====================================================================
-- 6. INTERACTIONS
-- =====================================================================
CREATE TABLE likes (
    user_id     UUID NOT NULL REFERENCES users(id)  ON DELETE CASCADE,
    video_id    UUID NOT NULL REFERENCES videos(id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, video_id)
);
CREATE INDEX idx_likes_video ON likes (video_id);

CREATE TABLE comments (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    video_id    UUID NOT NULL REFERENCES videos(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id)  ON DELETE CASCADE,
    parent_id   UUID REFERENCES comments(id) ON DELETE CASCADE,
    content     VARCHAR(500) NOT NULL,
    status      content_status NOT NULL DEFAULT 'VISIBLE',
    like_count  INTEGER NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_comments_video ON comments (video_id, created_at DESC);

-- Visionnages : très gros volume -> partitionné par mois
CREATE TABLE view_events (
    video_id    UUID        NOT NULL,
    user_id     UUID,
    watch_ms    INTEGER     NOT NULL,
    completed   BOOLEAN     NOT NULL DEFAULT FALSE,
    offline     BOOLEAN     NOT NULL DEFAULT FALSE,      -- vu depuis le cache hors-ligne
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
) PARTITION BY RANGE (created_at);
CREATE TABLE view_events_2026_10 PARTITION OF view_events
    FOR VALUES FROM ('2026-10-01') TO ('2026-11-01');
CREATE TABLE view_events_default PARTITION OF view_events DEFAULT;
CREATE INDEX idx_view_events_video ON view_events (video_id, created_at);

-- =====================================================================
-- 7. RAKIRÉ (parenté à plaisanterie)
-- Aucune ethnie n'est stockée sur les utilisateurs : seul le duel,
-- accepté par les deux parties, référence une alliance.
-- =====================================================================
CREATE TABLE rakire_groups (
    id            SERIAL PRIMARY KEY,
    name          VARCHAR(60) NOT NULL,
    country_code  CHAR(2)     NOT NULL,
    UNIQUE (name, country_code)
);

-- Catalogue des alliances reconnues, validé par des modérateurs locaux
CREATE TABLE rakire_alliances (
    id           SERIAL PRIMARY KEY,
    group_a_id   INTEGER NOT NULL REFERENCES rakire_groups(id),
    group_b_id   INTEGER NOT NULL REFERENCES rakire_groups(id),
    description  VARCHAR(300),
    active       BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (group_a_id < group_b_id),                     -- évite les doublons A-B / B-A
    UNIQUE (group_a_id, group_b_id)
);

CREATE TABLE rakire_duels (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    alliance_id         INTEGER NOT NULL REFERENCES rakire_alliances(id),
    challenger_id       UUID NOT NULL REFERENCES users(id),
    opponent_id         UUID NOT NULL REFERENCES users(id),
    challenge_video_id  UUID REFERENCES videos(id) ON DELETE SET NULL,
    response_video_id   UUID REFERENCES videos(id) ON DELETE SET NULL,
    status              duel_status NOT NULL DEFAULT 'PENDING',
    expires_at          TIMESTAMPTZ NOT NULL,            -- délai pour accepter
    voting_ends_at      TIMESTAMPTZ,
    challenger_votes    INTEGER NOT NULL DEFAULT 0,
    opponent_votes      INTEGER NOT NULL DEFAULT 0,
    winner_id           UUID REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    accepted_at         TIMESTAMPTZ,
    CHECK (challenger_id <> opponent_id)
);
CREATE INDEX idx_duels_opponent_pending ON rakire_duels (opponent_id) WHERE status = 'PENDING';
CREATE INDEX idx_duels_active ON rakire_duels (voting_ends_at) WHERE status = 'ACTIVE';

CREATE TABLE rakire_votes (
    duel_id       UUID NOT NULL REFERENCES rakire_duels(id) ON DELETE CASCADE,
    voter_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    voted_for_id  UUID NOT NULL REFERENCES users(id),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (duel_id, voter_id)
);

-- =====================================================================
-- 8. LIVES
-- Le chat en direct transite par WebSocket/Redis ; seuls l'essentiel
-- et les sanctions sont persistés ici.
-- =====================================================================
CREATE TABLE live_streams (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_id          UUID NOT NULL REFERENCES users(id),
    title            VARCHAR(150),
    status           live_status NOT NULL DEFAULT 'SCHEDULED',
    stream_key_hash  VARCHAR(128) NOT NULL,              -- jamais la clé en clair
    playback_key     VARCHAR(255),
    rakire_duel_id   UUID REFERENCES rakire_duels(id),   -- duel rakiré en direct
    city_id          INTEGER REFERENCES cities(id),
    scheduled_at     TIMESTAMPTZ,
    started_at       TIMESTAMPTZ,
    ended_at         TIMESTAMPTZ,
    peak_viewers     INTEGER NOT NULL DEFAULT 0,
    gift_total_xof   BIGINT  NOT NULL DEFAULT 0,
    recording_key    VARCHAR(255),                       -- replay éventuel
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_lives_now ON live_streams (started_at DESC) WHERE status = 'LIVE';

CREATE TABLE live_bans (
    live_id     UUID NOT NULL REFERENCES live_streams(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    banned_by   UUID NOT NULL REFERENCES users(id),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (live_id, user_id)
);

-- =====================================================================
-- 9. MESSAGERIE PRIVÉE (1 à 1)
-- =====================================================================
CREATE TABLE conversations (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pair_key         VARCHAR(80) NOT NULL UNIQUE,        -- "uuidMin:uuidMax" : une seule conversation par paire
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_message_at  TIMESTAMPTZ
);

CREATE TABLE conversation_members (
    conversation_id  UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    last_read_at     TIMESTAMPTZ,
    muted            BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (conversation_id, user_id)
);
CREATE INDEX idx_conv_members_user ON conversation_members (user_id);

CREATE TABLE messages (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id  UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    sender_id        UUID NOT NULL REFERENCES users(id),
    kind             message_kind NOT NULL DEFAULT 'TEXT',
    content          VARCHAR(2000),
    shared_video_id  UUID REFERENCES videos(id) ON DELETE SET NULL,
    media_key        VARCHAR(255),
    status           content_status NOT NULL DEFAULT 'VISIBLE',  -- masqué par l'anti-arnaque
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_messages_conv ON messages (conversation_id, created_at DESC);

-- =====================================================================
-- 10. NOTIFICATIONS
-- =====================================================================
CREATE TABLE notifications (
    id            BIGSERIAL PRIMARY KEY,
    recipient_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    actor_id      UUID REFERENCES users(id) ON DELETE CASCADE,
    type          notification_type NOT NULL,
    target_type   target_type,
    target_id     UUID,
    data          JSONB,                                 -- infos d'affichage (aperçu, compteur groupé...)
    read_at       TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_inbox  ON notifications (recipient_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (recipient_id) WHERE read_at IS NULL;

CREATE TABLE device_tokens (
    id          BIGSERIAL PRIMARY KEY,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token       VARCHAR(512) NOT NULL UNIQUE,            -- jeton FCM / APNs
    platform    device_platform NOT NULL,
    last_seen   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_device_tokens_user ON device_tokens (user_id);

CREATE TABLE notification_preferences (
    user_id  UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type     notification_type NOT NULL,
    push     BOOLEAN NOT NULL DEFAULT TRUE,
    in_app   BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (user_id, type)
);

-- =====================================================================
-- 11. CLASSEMENTS PAR VILLE / PAYS (calculés périodiquement par un job)
-- =====================================================================
CREATE TABLE leaderboard_entries (
    id            BIGSERIAL PRIMARY KEY,
    scope         ranking_scope  NOT NULL,
    city_id       INTEGER REFERENCES cities(id),
    country_code  CHAR(2) NOT NULL,
    period        ranking_period NOT NULL,
    period_start  DATE    NOT NULL,
    user_id       UUID    NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rank          INTEGER NOT NULL,
    score         BIGINT  NOT NULL,
    CHECK ((scope = 'CITY') = (city_id IS NOT NULL))
);
CREATE UNIQUE INDEX uq_leaderboard ON leaderboard_entries
    (scope, country_code, COALESCE(city_id, 0), period, period_start, user_id);
CREATE INDEX idx_leaderboard_lookup ON leaderboard_entries
    (scope, country_code, city_id, period, period_start, rank);

-- =====================================================================
-- 12. MODÉRATION
-- =====================================================================
CREATE TABLE reports (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    target_type  target_type   NOT NULL,
    target_id    UUID          NOT NULL,
    reason       report_reason NOT NULL,
    details      VARCHAR(500),
    status       report_status NOT NULL DEFAULT 'PENDING',
    reviewed_by  UUID REFERENCES users(id),
    reviewed_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_reports_pending ON reports (created_at) WHERE status = 'PENDING';

CREATE TABLE moderation_results (
    id           BIGSERIAL PRIMARY KEY,
    target_type  target_type NOT NULL,
    target_id    UUID        NOT NULL,
    provider     VARCHAR(50) NOT NULL,                   -- 'claude', 'openai', 'rules', 'human'...
    decision     moderation_decision NOT NULL,
    scores       JSONB,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_moderation_target ON moderation_results (target_type, target_id);

-- =====================================================================
-- 13. MONÉTISATION
-- =====================================================================
CREATE TABLE wallets (
    user_id       UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    coin_balance  BIGINT  NOT NULL DEFAULT 0 CHECK (coin_balance >= 0),
    earnings_xof  BIGINT  NOT NULL DEFAULT 0 CHECK (earnings_xof >= 0),
    version       INTEGER NOT NULL DEFAULT 0,            -- verrou optimiste
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE coin_packages (
    id         SERIAL PRIMARY KEY,
    coins      INTEGER NOT NULL,
    price_xof  BIGINT  NOT NULL,
    active     BOOLEAN NOT NULL DEFAULT TRUE
);

-- Paiements entrants Mobile Money (pièces ou billets)
CREATE TABLE payments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID NOT NULL REFERENCES users(id),
    purpose         payment_purpose NOT NULL,
    package_id      INTEGER REFERENCES coin_packages(id),
    ticket_type_id  INTEGER REFERENCES ticket_types(id),
    quantity        INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    amount_xof      BIGINT  NOT NULL,
    provider        VARCHAR(30) NOT NULL,                -- 'ORANGE_MONEY', 'MOOV_MONEY'...
    external_ref    VARCHAR(100) UNIQUE,                 -- idempotence opérateur
    status          payment_status NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    confirmed_at    TIMESTAMPTZ,
    CHECK ((purpose = 'COINS'  AND package_id IS NOT NULL AND ticket_type_id IS NULL) OR
           (purpose = 'TICKET' AND ticket_type_id IS NOT NULL AND package_id IS NULL))
);

CREATE TABLE tickets (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_type_id  INTEGER NOT NULL REFERENCES ticket_types(id),
    buyer_id        UUID NOT NULL REFERENCES users(id),
    payment_id      UUID NOT NULL REFERENCES payments(id),
    code            VARCHAR(64) NOT NULL UNIQUE,         -- contenu du QR code (aléatoire, non devinable)
    status          ticket_status NOT NULL DEFAULT 'VALID',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    used_at         TIMESTAMPTZ
);
CREATE INDEX idx_tickets_buyer ON tickets (buyer_id);

CREATE TABLE gifts (
    id           SERIAL PRIMARY KEY,
    name         VARCHAR(50) NOT NULL,
    icon_key     VARCHAR(255) NOT NULL,
    category     gift_category NOT NULL DEFAULT 'STANDARD',  -- cadeaux de réconciliation rakiré
    coin_cost    INTEGER NOT NULL,
    creator_xof  BIGINT  NOT NULL,                       -- part reversée au créateur
    active       BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE gift_sends (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id    UUID NOT NULL REFERENCES users(id),
    receiver_id  UUID NOT NULL REFERENCES users(id),
    gift_id      INTEGER NOT NULL REFERENCES gifts(id),
    video_id     UUID REFERENCES videos(id) ON DELETE SET NULL,
    live_id      UUID REFERENCES live_streams(id) ON DELETE SET NULL,
    duel_id      UUID REFERENCES rakire_duels(id) ON DELETE SET NULL,
    quantity     INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    coins_spent  BIGINT  NOT NULL,
    creator_xof  BIGINT  NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_gift_sends_receiver ON gift_sends (receiver_id, created_at DESC);
CREATE INDEX idx_gift_sends_live     ON gift_sends (live_id) WHERE live_id IS NOT NULL;

CREATE TABLE payouts (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID NOT NULL REFERENCES users(id),
    amount_xof    BIGINT NOT NULL CHECK (amount_xof > 0),
    provider      VARCHAR(30) NOT NULL,
    phone         VARCHAR(20) NOT NULL,
    external_ref  VARCHAR(100) UNIQUE,
    status        payout_status NOT NULL DEFAULT 'REQUESTED',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at  TIMESTAMPTZ
);

-- Grand livre : append-only, jamais modifié ni supprimé.
CREATE TABLE ledger_entries (
    id            BIGSERIAL PRIMARY KEY,
    user_id       UUID NOT NULL REFERENCES users(id),
    kind          ledger_kind NOT NULL,
    coins_delta   BIGINT NOT NULL DEFAULT 0,
    xof_delta     BIGINT NOT NULL DEFAULT 0,
    reference_id  UUID,                                  -- payment, gift_send, ticket ou payout
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_ledger_user ON ledger_entries (user_id, created_at DESC);
