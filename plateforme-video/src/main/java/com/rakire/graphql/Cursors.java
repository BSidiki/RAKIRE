package com.rakire.graphql;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Curseurs de pagination : opaques pour le client, lisibles par le serveur.
 *
 * <p>Ils encodent la position exacte de la dernière ligne rendue, pas un décalage. Un
 * OFFSET ferait sauter ou réapparaître des lignes dès qu'un abonnement est créé pendant
 * la consultation — d'autant plus visible sur des listes triées par date.
 *
 * <p>Encodés en Base64 pour décourager toute interprétation côté client : le format est un
 * détail interne, susceptible de changer sans que l'application mobile ait à le savoir.
 */
public final class Cursors {

    private static final String SEPARATEUR = "|";

    private Cursors() {
    }

    public static String encode(Object... parties) {
        StringBuilder brut = new StringBuilder();
        for (int i = 0; i < parties.length; i++) {
            if (i > 0) {
                brut.append(SEPARATEUR);
            }
            brut.append(parties[i]);
        }
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(brut.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** @throws ApiException si le curseur ne vient pas de {@link #encode} */
    public static String[] decode(String cursor, int nombreDeParties) {
        try {
            String brut = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parties = brut.split("\\" + SEPARATEUR, -1);
            if (parties.length != nombreDeParties) {
                throw invalide();
            }
            return parties;
        } catch (IllegalArgumentException e) {
            throw invalide();
        }
    }

    private static ApiException invalide() {
        return new ApiException(ErrorCode.INVALID_CURSOR,
                "Curseur de pagination invalide, rechargez la liste");
    }
}
