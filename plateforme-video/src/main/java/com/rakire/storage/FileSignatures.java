package com.rakire.storage;

import java.util.Arrays;

/**
 * Reconnaît le format réel d'un fichier à partir de ses premiers octets.
 *
 * <p>Le {@code Content-Type} annoncé par le client ne prouve rien : c'est une chaîne qu'un
 * client modifié choisit librement. Les octets, eux, ne mentent pas — presque tous les
 * formats commencent par une signature fixe.
 *
 * <p>Ce n'est pas une garantie absolue : un fichier peut commencer comme une image et
 * contenir n'importe quoi ensuite. C'est en revanche ce qui distingue un envoi honnête d'un
 * exécutable rebaptisé {@code image/jpeg}, et c'est la condition posée par R18 avant de
 * recopier quoi que ce soit vers le bucket servi au public.
 */
public final class FileSignatures {

    /** Assez pour toutes les signatures reconnues ici : la plus tardive finit à l'octet 12. */
    public static final int OCTETS_NECESSAIRES = 16;

    private FileSignatures() {
    }

    /**
     * Le type réel du contenu, ou {@code null} s'il n'est pas reconnu.
     *
     * <p>Rendre {@code null} plutôt que de deviner est délibéré : un format inconnu doit
     * être refusé, jamais accepté par défaut.
     */
    public static String detecter(byte[] debut) {
        if (debut == null || debut.length < 4) {
            return null;
        }
        if (commencePar(debut, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (commencePar(debut, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        // WebP : « RIFF » puis quatre octets de taille, puis « WEBP ».
        if (commencePar(debut, 'R', 'I', 'F', 'F') && aLaPosition(debut, 8, 'W', 'E', 'B', 'P')) {
            return "image/webp";
        }
        if (debut.length >= 12 && aLaPosition(debut, 4, 'f', 't', 'y', 'p')) {
            return typeIsoBmff(debut);
        }
        // Ogg, utilisé pour les messages vocaux.
        if (commencePar(debut, 'O', 'g', 'g', 'S')) {
            return "audio/ogg";
        }
        // MP3 : soit une étiquette ID3, soit directement une trame.
        if (commencePar(debut, 'I', 'D', '3')
                || (debut.length >= 2 && (debut[0] & 0xFF) == 0xFF
                    && (debut[1] & 0xE0) == 0xE0)) {
            return "audio/mpeg";
        }
        return null;
    }

    /**
     * Distingue les conteneurs ISO-BMFF, qui partagent tous la même en-tête {@code ftyp}.
     *
     * <p>MP4 et QuickTime sont si proches que seule la marque de compatibilité les sépare —
     * et un fichier audio {@code .m4a} est un MP4 sans piste vidéo.
     */
    private static String typeIsoBmff(byte[] debut) {
        String marque = new String(debut, 8, 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (marque.startsWith("qt")) {
            return "video/quicktime";
        }
        if (marque.startsWith("M4A")) {
            return "audio/mp4";
        }
        return "video/mp4";
    }

    private static boolean commencePar(byte[] donnees, int... attendus) {
        return aLaPosition(donnees, 0, attendus);
    }

    private static boolean aLaPosition(byte[] donnees, int depart, int... attendus) {
        if (donnees.length < depart + attendus.length) {
            return false;
        }
        return Arrays.equals(
                Arrays.copyOfRange(donnees, depart, depart + attendus.length),
                versOctets(attendus));
    }

    private static byte[] versOctets(int[] valeurs) {
        byte[] octets = new byte[valeurs.length];
        for (int i = 0; i < valeurs.length; i++) {
            octets[i] = (byte) valeurs[i];
        }
        return octets;
    }
}
