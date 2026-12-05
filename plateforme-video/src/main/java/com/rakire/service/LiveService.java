package com.rakire.service;

import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.live.LiveBan;
import com.rakire.domain.live.LiveBanId;
import com.rakire.domain.live.LiveStream;
import com.rakire.domain.rakire.RakireDuel;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.LiveBanRepository;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.repository.RakireDuelRepository;
import com.rakire.repository.UserRepository;
import com.rakire.security.AuthProperties;
import com.rakire.security.Hashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Lives : ouverture, chat, sanctions, clôture. */
@Service
public class LiveService {

    private static final Logger log = LoggerFactory.getLogger(LiveService.class);

    /** Longueur maximale d'un message de chat : un live va vite, on n'y écrit pas des pavés. */
    private static final int CHAT_MAX = 300;

    private final LiveStreamRepository lives;
    private final LiveBanRepository bans;
    private final RakireDuelRepository duels;
    private final UserRepository users;
    private final LiveActivityPublisher activites;
    private final LiveProperties properties;
    private final AuthProperties auth;
    private final Clock clock;

    public LiveService(LiveStreamRepository lives, LiveBanRepository bans,
                       RakireDuelRepository duels, UserRepository users,
                       LiveActivityPublisher activites, LiveProperties properties,
                       AuthProperties auth, Clock clock) {
        this.lives = lives;
        this.bans = bans;
        this.duels = duels;
        this.users = users;
        this.activites = activites;
        this.properties = properties;
        this.auth = auth;
        this.clock = clock;
    }

    /**
     * Le live et ses identifiants de diffusion.
     *
     * <p>La clé n'apparaît qu'ici, une seule fois : seul son condensat est conservé. Qui la
     * perd en demande une autre ; personne, pas même nous, ne peut la retrouver.
     */
    public record Ouverture(LiveStream live, String ingestUrl, String streamKey) {}

    public record Page(List<LiveStream> items, String nextCursor, boolean hasMore) {}

    /**
     * Ouvre un live.
     *
     * <p>Deux conditions, vérifiées côté serveur : le compte doit être autorisé à diffuser
     * ({@code liveEnabled}) et atteindre {@code app.auth.min-live-age}. Un direct ne se
     * rattrape pas — ce qui y est dit est vu avant qu'un modérateur puisse intervenir —
     * ce qui justifie un seuil plus élevé que pour le reste de la plateforme.
     */
    @Transactional
    public Ouverture ouvrir(UUID moi, String titre, Instant prevuA, UUID duelId) {
        User hote = users.findById(moi)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));

        if (!hote.isLiveEnabled()) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Votre compte n'est pas autorisé à diffuser en direct");
        }
        if (age(hote) < auth.minLiveAge()) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Le direct est réservé aux personnes de " + auth.minLiveAge() + " ans ou plus");
        }

        String cle = Hashing.randomToken(32);
        LiveStream live = new LiveStream();
        live.setHost(hote);
        live.setTitle(titreNettoye(titre));
        live.setStreamKeyHash(Hashing.sha256Hex(cle));
        live.setCity(hote.getCity());
        live.setScheduledAt(prevuA);
        live.setStatus(prevuA == null ? LiveStatus.LIVE : LiveStatus.SCHEDULED);
        if (prevuA == null) {
            live.setStartedAt(Instant.now(clock));
        }
        if (duelId != null) {
            live.setRakireDuel(duelEnCours(duelId, moi));
        }

        LiveStream enregistre = lives.save(live);
        // Une adresse par direct : le serveur de diffusion sait ainsi quel direct on lui
        // pousse, et la clé, passée à part (?key=), ne figure jamais dans le chemin de
        // lecture, qui est public.
        return new Ouverture(enregistre, properties.ingestUrl() + "/" + enregistre.getId(), cle);
    }

    /** Termine le live. Seul l'hôte le peut ; un modérateur passe par la modération. */
    @Transactional
    public LiveStream terminer(UUID moi, UUID liveId) {
        LiveStream live = lives.findById(liveId)
                .filter(l -> l.getHost().getId().equals(moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce direct est introuvable"));

        if (live.getStatus() == LiveStatus.ENDED || live.getStatus() == LiveStatus.TERMINATED) {
            return live;   // idempotent : un double appui ne change rien
        }
        live.setStatus(LiveStatus.ENDED);
        live.setEndedAt(Instant.now(clock));

        // Prévient les spectateurs : sans cela, leur lecteur attendrait indéfiniment une
        // suite qui ne viendra pas.
        activites.publish(LiveActivity.termine(liveId, Instant.now(clock)));
        return live;
    }

    /**
     * Envoie un message dans le chat.
     *
     * <p>Rien n'est écrit en base : le chat d'un live est éphémère par nature, et le
     * persister ferait grossir sans fin une table que personne ne relit. Les sanctions,
     * elles, sont conservées.
     */
    @Transactional(readOnly = true)
    public LiveActivity ecrireAuChat(UUID moi, UUID liveId, String contenu) {
        LiveStream live = enDirect(liveId);

        if (bans.existsById(new LiveBanId(liveId, moi))) {
            // Même message que pour un compte banni ailleurs : inutile d'expliquer.
            throw new ApiException(ErrorCode.FORBIDDEN, "Vous ne pouvez pas écrire dans ce direct");
        }
        String texte = contenu == null ? "" : contenu.trim();
        if (texte.isEmpty() || texte.length() > CHAT_MAX) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Un message de direct doit faire entre 1 et " + CHAT_MAX + " caractères");
        }

        LiveActivity message = LiveActivity.chat(live.getId(), UUID.randomUUID(), moi,
                texte, Instant.now(clock));
        activites.publish(message);
        return message;
    }

    /**
     * Bannit une personne du chat d'un live.
     *
     * <p>Réservé à l'hôte : c'est lui qui tient son salon. Un modérateur de la plateforme
     * dispose d'outils distincts, qui relèvent du module de modération.
     */
    @Transactional
    public boolean bannir(UUID moi, UUID liveId, UUID banniId) {
        LiveStream live = lives.findById(liveId)
                .filter(l -> l.getHost().getId().equals(moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce direct est introuvable"));

        if (banniId.equals(live.getHost().getId())) {
            throw new ApiException(ErrorCode.SELF_ACTION, "Vous ne pouvez pas vous bannir");
        }
        if (bans.existsById(new LiveBanId(liveId, banniId))) {
            return true;   // idempotent
        }
        LiveBan ban = new LiveBan();
        ban.setId(new LiveBanId(liveId, banniId));
        ban.setBannedBy(moi);
        bans.save(ban);
        return true;
    }

    @Transactional(readOnly = true)
    public LiveStream parId(UUID liveId) {
        return lives.findById(liveId).orElse(null);
    }

    @Transactional(readOnly = true)
    public Page enCours(Instant apresDate, UUID apresId, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        List<LiveStream> trouves = apresDate == null
                ? lives.enDirectFirst(LiveStatus.LIVE, page)
                : lives.enDirectAfter(LiveStatus.LIVE, apresDate, apresId, page);

        boolean encore = trouves.size() > taille;
        List<LiveStream> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        LiveStream dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(dernier.getStartedAt(), dernier.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }

    /**
     * Flux des événements, avec comptage des spectateurs.
     *
     * <p>L'arrivée et le départ encadrent l'abonnement lui-même : c'est la seule mesure
     * fiable de qui regarde, un spectateur qui ferme l'application ne prévenant jamais.
     * Chaque mouvement est annoncé aux autres, qui voient le nombre évoluer en direct.
     */
    public reactor.core.publisher.Flux<LiveActivity> flux(UUID liveId) {
        return activites.forLive(liveId)
                .doOnSubscribe(s -> annoncerLesSpectateurs(liveId, activites.arrivee(liveId)))
                .doFinally(fin -> annoncerLesSpectateurs(liveId, activites.depart(liveId)));
    }

    /**
     * Annonce un cadeau aux spectateurs du direct.
     *
     * <p>Silencieuse par conception : le cadeau est déjà enregistré et le grand livre
     * écrit. Faire échouer un don parce que l'animation n'a pas pu être diffusée serait
     * absurde — et coûteux, puisque l'argent a bougé.
     */
    public void annoncerUnCadeau(UUID liveId, com.rakire.domain.monetization.GiftSend envoi) {
        try {
            activites.publish(LiveActivity.cadeau(liveId, envoi.getId(),
                    envoi.getSender().getId(), Instant.now(clock)));
        } catch (RuntimeException e) {
            log.warn("Cadeau {} non annoncé dans le direct {} : {}",
                    envoi.getId(), liveId, e.toString());
        }
    }

    /** Adresse HLS du direct, ou {@code null} si aucune image n'est encore arrivée. */
    public String adresseDeLecture(LiveStream live) {
        if (live.getPlaybackKey() == null || properties.playbackBaseUrl() == null) {
            return null;
        }
        return properties.playbackBaseUrl() + "/" + live.getPlaybackKey() + "/index.m3u8";
    }

    /** Nombre de spectateurs actuellement connectés à ce live. */
    public int spectateurs(UUID liveId) {
        return activites.spectateurs(liveId);
    }

    private void annoncerLesSpectateurs(UUID liveId, int combien) {
        activites.publish(LiveActivity.spectateurs(liveId, combien, Instant.now(clock)));
        mettreAJourLePic(liveId, combien);
    }

    /**
     * Retient le maximum atteint.
     *
     * <p>Déléguée au dépôt, qui porte la transaction : appelée depuis un callback Reactor,
     * une méthode {@code @Transactional} de cette classe n'en aurait aucune, et le pic
     * n'aurait jamais été écrit.
     */
    public void mettreAJourLePic(UUID liveId, int combien) {
        lives.retenirLePic(liveId, combien);
    }

    private LiveStream enDirect(UUID liveId) {
        return lives.findById(liveId)
                .filter(l -> l.getStatus() == LiveStatus.LIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                        "Ce direct est introuvable ou terminé"));
    }

    /** Le duel doit être en cours et me concerner : on ne diffuse pas le duel d'autrui. */
    private RakireDuel duelEnCours(UUID duelId, UUID moi) {
        return duels.findById(duelId)
                .filter(d -> d.getChallenger().getId().equals(moi)
                        || d.getOpponent().getId().equals(moi))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce duel est introuvable"));
    }

    private static String titreNettoye(String titre) {
        if (titre == null) {
            return null;
        }
        String propre = titre.trim();
        if (propre.isEmpty()) {
            return null;
        }
        return propre.length() <= 150 ? propre : propre.substring(0, 150);
    }

    private int age(User user) {
        LocalDate naissance = user.getBirthDate();
        if (naissance == null) {
            return 0;   // âge inconnu : on refuse plutôt que de supposer
        }
        return Period.between(naissance, LocalDate.now(clock.withZone(ZoneOffset.UTC))).getYears();
    }
}
