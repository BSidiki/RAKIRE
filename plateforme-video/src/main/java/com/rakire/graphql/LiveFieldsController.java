package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.live.LiveStream;
import com.rakire.domain.user.User;
import com.rakire.service.LiveActivity;
import com.rakire.service.LiveService;
import org.dataloader.DataLoader;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Champs des types LiveStream, LiveActivity et LiveChatMessage.
 *
 * <p>Les relations d'un live sont paresseuses et {@code open-in-view} est désactivé :
 * chacune passe par un chargeur (R6).
 */
@Controller
public class LiveFieldsController {

    private final LiveService lives;
    private final com.rakire.repository.GiftSendRepository giftSends;

    public LiveFieldsController(LiveService lives,
                                com.rakire.repository.GiftSendRepository giftSends) {
        this.lives = lives;
        this.giftSends = giftSends;
    }

    // ---------------------------------------------------------------- LiveStream

    @SchemaMapping(typeName = "LiveStream", field = "host")
    public CompletableFuture<User> host(LiveStream live, DataLoader<UUID, User> usersById) {
        return usersById.load(live.getHost().getId());
    }

    @SchemaMapping(typeName = "LiveStream", field = "city")
    public CompletableFuture<City> city(LiveStream live, DataLoader<Integer, City> userCities) {
        return live.getCity() == null
                ? CompletableFuture.completedFuture(null)
                : userCities.load(live.getCity().getId());
    }

    /**
     * Adresse de lecture HLS du direct, servie par le serveur de diffusion et non par le
     * CDN des vidéos.
     *
     * <p>Nulle tant qu'aucune image n'est arrivée : le chemin n'est renseigné que lorsque
     * le serveur de diffusion annonce le flux (R33).
     */
    @SchemaMapping(typeName = "LiveStream", field = "playbackUrl")
    public String playbackUrl(LiveStream live) {
        return lives.adresseDeLecture(live);
    }

    /** Compté en direct, jamais lu en base : c'est un état, pas une donnée. */
    @SchemaMapping(typeName = "LiveStream", field = "viewerCount")
    public int viewerCount(LiveStream live) {
        return lives.spectateurs(live.getId());
    }

    // ---------------------------------------------------------------- LiveActivity

    @SchemaMapping(typeName = "LiveActivity", field = "message")
    public LiveActivity message(LiveActivity activite) {
        // Le même objet sert d'événement et de message : seuls les champs du type CHAT
        // sont remplis, et le schéma n'expose que ceux-là sous LiveChatMessage.
        return activite.contenu() == null ? null : activite;
    }

    /** Le cadeau offert, rechargé en base : l'événement n'en porte que l'identifiant. */
    @SchemaMapping(typeName = "LiveActivity", field = "gift")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.rakire.domain.monetization.GiftSend gift(LiveActivity activite) {
        return activite.giftSendId() == null
                ? null
                : giftSends.findById(activite.giftSendId()).orElse(null);
    }

    // ---------------------------------------------------------------- LiveChatMessage

    @SchemaMapping(typeName = "LiveChatMessage", field = "id")
    public UUID id(LiveActivity activite) {
        return activite.messageId();
    }

    @SchemaMapping(typeName = "LiveChatMessage", field = "liveId")
    public UUID liveId(LiveActivity activite) {
        return activite.liveId();
    }

    @SchemaMapping(typeName = "LiveChatMessage", field = "author")
    public CompletableFuture<User> author(LiveActivity activite, DataLoader<UUID, User> usersById) {
        return usersById.load(activite.auteurId());
    }

    @SchemaMapping(typeName = "LiveChatMessage", field = "content")
    public String content(LiveActivity activite) {
        return activite.contenu();
    }

    @SchemaMapping(typeName = "LiveChatMessage", field = "createdAt")
    public java.time.Instant createdAt(LiveActivity activite) {
        return activite.horodatage();
    }
}
