-- =====================================================================
-- V3 : index nécessaires au module utilisateurs
-- (recherche, lecture inverse des blocages)
-- =====================================================================

-- user_blocks n'avait qu'une clé primaire (blocker_id, blocked_id), qui ne sert que
-- dans le sens « qui ai-je bloqué ». La question inverse — « qui m'a bloqué » — est
-- posée à chaque affichage de profil : sans cet index, elle balaie toute la table.
CREATE INDEX idx_user_blocks_blocked ON user_blocks (blocked_id);

-- Recherche d'utilisateurs par début de nom.
-- text_pattern_ops est indispensable : avec une collation autre que « C », un index
-- btree ordinaire n'est pas utilisable par LIKE 'prefixe%'.
CREATE INDEX idx_users_username_prefix ON users (username text_pattern_ops);

-- display_name est saisi librement, donc comparé en minuscules. L'index porte sur
-- l'expression exacte utilisée par la requête, sinon il est ignoré.
CREATE INDEX idx_users_display_name_prefix ON users (lower(display_name) text_pattern_ops);

-- Classement des résultats de recherche et des listes d'abonnés.
CREATE INDEX idx_users_follower_count ON users (follower_count DESC, id);
