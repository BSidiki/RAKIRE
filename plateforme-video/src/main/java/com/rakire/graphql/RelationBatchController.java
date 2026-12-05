package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.event.Event;
import com.rakire.domain.event.Ticket;
import com.rakire.domain.event.TicketType;
import com.rakire.domain.live.LiveStream;
import com.rakire.domain.monetization.Gift;
import com.rakire.domain.monetization.GiftSend;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.rakire.RakireGroup;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
import com.rakire.repository.CityRepository;
import com.rakire.repository.EventRepository;
import com.rakire.repository.GiftRepository;
import com.rakire.repository.RakireDuelRepository;
import com.rakire.repository.RakireGroupRepository;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.TicketTypeRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import org.hibernate.Hibernate;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.stereotype.Controller;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Les relations « vers un seul objet » exposées par GraphQL, rechargées par lots.
 *
 * <p>Ces relations sont paresseuses côté JPA, et {@code open-in-view} est désactivé : laissé
 * au résolveur par défaut, GraphQL lit le proxy <strong>après</strong> la fermeture de la
 * transaction et échoue sur une {@code LazyInitializationException}. C'est arrivé trois fois
 * — l'auteur des vidéos, celui des commentaires, puis le son des vidéos — avant qu'un audit
 * ne trouve les neuf relations de cette classe.
 *
 * <p>Chaque relation est donc rechargée explicitement (règle 4.2), et <strong>par
 * lot</strong> : une page de vingt vidéos coûte une requête pour leurs sons, pas vingt.
 * L'identifiant est lu sur le proxy, ce qui ne l'initialise pas.
 *
 * <p>Un résolveur qui se contente de renvoyer la relation ({@code return video.getAuthor()})
 * ne vaut pas mieux que pas de résolveur : il suppose que la requête d'origine l'a chargée,
 * ce qui est vrai dans les fils et faux ailleurs — la vidéo renvoyée par {@code likeVideo}
 * portait un auteur non chargé. Ici, une relation déjà chargée est réutilisée telle
 * quelle ; les autres sont rechargées, quelle que soit la façon dont la source a été lue.
 *
 * <p>{@code LazyRelationsRuleTest} vérifie au démarrage que chaque relation paresseuse du
 * schéma est servie par un {@code @BatchMapping} : ni oubliée, ni simplement renvoyée.
 */
@Controller
public class RelationBatchController {

    private final SoundRepository sounds;
    private final VideoRepository videos;
    private final EventRepository events;
    private final CityRepository cities;
    private final UserRepository users;
    private final GiftRepository gifts;
    private final RakireGroupRepository groups;
    private final TicketTypeRepository ticketTypes;
    private final RakireDuelRepository duels;

    public RelationBatchController(SoundRepository sounds, VideoRepository videos,
                                   EventRepository events, CityRepository cities,
                                   UserRepository users, GiftRepository gifts,
                                   RakireGroupRepository groups,
                                   TicketTypeRepository ticketTypes,
                                   RakireDuelRepository duels) {
        this.sounds = sounds;
        this.videos = videos;
        this.events = events;
        this.cities = cities;
        this.users = users;
        this.gifts = gifts;
        this.groups = groups;
        this.ticketTypes = ticketTypes;
        this.duels = duels;
    }

    // ------------------------------------------------------------------ Video

    @BatchMapping(typeName = "Video", field = "author")
    public Map<Video, User> author(List<Video> sources) {
        return recharger(sources, Video::getAuthor, User::getId, users::findAllById);
    }

    @BatchMapping(typeName = "Video", field = "sound")
    public Map<Video, Sound> sound(List<Video> sources) {
        return recharger(sources, Video::getSound, Sound::getId, sounds::findAllById);
    }

    /** La vidéo d'origine d'un duo ou d'un collage, auteur compris. */
    @BatchMapping(typeName = "Video", field = "parentVideo")
    public Map<Video, Video> parentVideo(List<Video> sources) {
        return recharger(sources, Video::getParentVideo, Video::getId, videos::avecAuteur);
    }

    @BatchMapping(typeName = "Video", field = "event")
    public Map<Video, Event> event(List<Video> sources) {
        return recharger(sources, Video::getEvent, Event::getId, events::findAllById);
    }

    @BatchMapping(typeName = "Video", field = "city")
    public Map<Video, City> city(List<Video> sources) {
        return recharger(sources, Video::getCity, City::getId, cities::findAllById);
    }

    // ---------------------------------------------------------------- Comment

    /** L'auteur d'un commentaire ; l'entité le nomme {@code user}. */
    @BatchMapping(typeName = "Comment", field = "author")
    public Map<Comment, User> commentAuthor(List<Comment> sources) {
        return recharger(sources, Comment::getUser, User::getId, users::findAllById);
    }

    // ----------------------------------------------------------------- Ticket

    @BatchMapping(typeName = "Ticket", field = "ticketType")
    public Map<Ticket, TicketType> ticketType(List<Ticket> sources) {
        return recharger(sources, Ticket::getTicketType, TicketType::getId,
                ticketTypes::findAllById);
    }

    /**
     * L'événement d'un billet, qui passe par son tarif : deux relations paresseuses à la
     * suite. On recharge d'abord les tarifs, puis leurs événements — deux requêtes pour
     * toute la page, et jamais un proxy traversé.
     */
    @BatchMapping(typeName = "Ticket", field = "event")
    public Map<Ticket, Event> ticketEvent(List<Ticket> sources) {
        Map<Ticket, TicketType> tarifs = ticketType(sources);
        List<TicketType> distincts = List.copyOf(new LinkedHashSet<>(tarifs.values()));
        Map<TicketType, Event> evenements = recharger(
                distincts, TicketType::getEvent, Event::getId, events::findAllById);
        Map<Ticket, Event> resultat = new IdentityHashMap<>();
        tarifs.forEach((billet, tarif) -> {
            Event evenement = evenements.get(tarif);
            if (evenement != null) {
                resultat.put(billet, evenement);
            }
        });
        return resultat;
    }

    // ------------------------------------------------------------- LiveStream

    @BatchMapping(typeName = "LiveStream", field = "rakireDuel")
    public Map<LiveStream, RakireDuel> liveDuel(List<LiveStream> sources) {
        return recharger(sources, LiveStream::getRakireDuel, RakireDuel::getId,
                duels::findAllById);
    }

    // --------------------------------------------------------------- GiftSend

    @BatchMapping(typeName = "GiftSend", field = "sender")
    public Map<GiftSend, User> sender(List<GiftSend> sources) {
        return recharger(sources, GiftSend::getSender, User::getId, users::findAllById);
    }

    @BatchMapping(typeName = "GiftSend", field = "receiver")
    public Map<GiftSend, User> receiver(List<GiftSend> sources) {
        return recharger(sources, GiftSend::getReceiver, User::getId, users::findAllById);
    }

    @BatchMapping(typeName = "GiftSend", field = "gift")
    public Map<GiftSend, Gift> gift(List<GiftSend> sources) {
        return recharger(sources, GiftSend::getGift, Gift::getId, gifts::findAllById);
    }

    // --------------------------------------------------------- RakireAlliance

    @BatchMapping(typeName = "RakireAlliance", field = "groupA")
    public Map<RakireAlliance, RakireGroup> groupA(List<RakireAlliance> sources) {
        return recharger(sources, RakireAlliance::getGroupA, RakireGroup::getId,
                groups::findAllById);
    }

    @BatchMapping(typeName = "RakireAlliance", field = "groupB")
    public Map<RakireAlliance, RakireGroup> groupB(List<RakireAlliance> sources) {
        return recharger(sources, RakireAlliance::getGroupB, RakireGroup::getId,
                groups::findAllById);
    }

    // ------------------------------------------------------------------ outil

    /**
     * Recharge en une requête la relation de chaque source.
     *
     * <p>Les clés du résultat sont les objets sources eux-mêmes, comparés par identité : deux
     * entités détachées distinctes ne sont pas « égales » au sens JPA, et c'est bien chaque
     * instance reçue qu'il faut retrouver. Une source sans relation n'a pas d'entrée : GraphQL
     * rend alors {@code null}, ce que le schéma prévoit pour ces champs.
     */
    private static <S, T, K> Map<S, T> recharger(List<S> sources,
                                                 Function<S, T> relation,
                                                 Function<T, K> identifiant,
                                                 Function<Collection<K>, ? extends Iterable<T>> charger) {
        Map<S, T> resultat = new IdentityHashMap<>();
        Map<S, K> cleParSource = new IdentityHashMap<>();
        Set<K> cles = new LinkedHashSet<>();
        for (S source : sources) {
            T relie = relation.apply(source);
            if (relie == null) {
                continue;
            }
            if (Hibernate.isInitialized(relie)) {
                // Déjà chargée par la requête d'origine (un @EntityGraph dans les fils) :
                // inutile de la relire.
                resultat.put(source, relie);
            } else {
                // Lire l'identifiant d'un proxy Hibernate ne l'initialise pas.
                K cle = identifiant.apply(relie);
                cleParSource.put(source, cle);
                cles.add(cle);
            }
        }
        if (cles.isEmpty()) {
            return resultat;
        }

        Map<K, T> chargees = new java.util.HashMap<>();
        for (T entite : charger.apply(cles)) {
            chargees.put(identifiant.apply(entite), entite);
        }

        cleParSource.forEach((source, cle) -> {
            T entite = chargees.get(cle);
            if (entite != null) {
                resultat.put(source, entite);
            }
        });
        return resultat;
    }
}
