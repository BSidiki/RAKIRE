package com.rakire.storage;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Clés des objets bruts : {@code uploads/{userId}/{usage}/{uuid}}.
 *
 * <p><strong>Toujours générées par le serveur.</strong> Si le client choisissait la clé, il
 * pourrait écrire sous le préfixe de quelqu'un d'autre, écraser un fichier existant, ou
 * référencer ensuite l'objet d'un tiers. L'identifiant de l'utilisateur est inscrit dans
 * la clé, ce qui rend la vérification d'appartenance immédiate et sans accès à la base.
 */
public final class ObjectKeys {

    private static final String PREFIXE = "uploads/";

    private static final Pattern CLE = Pattern.compile(
            "^uploads/([0-9a-fA-F-]{36})/([a-z-]+)/([0-9a-fA-F-]{36})$");

    private ObjectKeys() {
    }

    public static String nouvelle(UUID userId, UploadUsage usage) {
        return PREFIXE + userId + "/" + usage.segment() + "/" + UUID.randomUUID();
    }

    /**
     * Clé du même fichier une fois publié : {@code {usage}/{userId}/{uuid}}.
     *
     * <p>Préfixe distinct de {@code uploads/} à dessein. Les deux buckets ne se confondent
     * jamais, et une clé lue quelque part dit d'elle-même si elle désigne un brut jamais
     * vérifié ou un fichier validé, servi au public.
     */
    public static String publiee(UUID userId, UploadUsage usage) {
        return usage.segment() + "s/" + userId + "/" + UUID.randomUUID();
    }

    /** Vrai si la clé est bien formée, appartient à cet utilisateur et correspond à cet usage. */
    public static boolean appartientA(String key, UUID userId, UploadUsage usage) {
        if (key == null) {
            return false;
        }
        Matcher m = CLE.matcher(key);
        if (!m.matches()) {
            return false;
        }
        return m.group(1).equalsIgnoreCase(userId.toString())
                && m.group(2).equals(usage.segment());
    }
}
