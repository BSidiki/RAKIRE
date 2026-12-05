package com.rakire.graphql;

import com.rakire.domain.monetization.Gift;
import com.rakire.media.MediaUrls;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Champs calculés d'un cadeau.
 *
 * <p>{@code iconUrl} n'avait pas de résolveur : le champ est obligatoire, l'entité n'en a
 * pas, et la requête {@code gifts} aurait échoué dès le premier cadeau en base — ce que
 * personne n'avait vu tant que le catalogue était vide.
 */
@Controller
public class GiftFieldsController {

    private final MediaUrls mediaUrls;

    public GiftFieldsController(MediaUrls mediaUrls) {
        this.mediaUrls = mediaUrls;
    }

    @SchemaMapping(typeName = "Gift", field = "iconUrl")
    public String iconUrl(Gift gift) {
        return mediaUrls.url(gift.getIconKey());
    }

    /** « gifts/kola » → « kola ». */
    @SchemaMapping(typeName = "Gift", field = "code")
    public String code(Gift gift) {
        String cle = gift.getIconKey();
        int barre = cle.lastIndexOf('/');
        String nom = barre < 0 ? cle : cle.substring(barre + 1);
        int point = nom.lastIndexOf('.');
        return point < 0 ? nom : nom.substring(0, point);
    }
}
