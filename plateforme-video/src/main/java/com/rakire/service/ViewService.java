package com.rakire.service;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.ratelimit.IpKeys;
import com.rakire.ratelimit.RateLimitProperties;
import com.rakire.ratelimit.RateLimiter;
import com.rakire.repository.VideoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Enregistrement des visionnages.
 *
 * <p>Envoyés par lots, y compris ceux faits hors-ligne et synchronisés plus tard : c'est la
 * contrepartie du préchargement en Wi-Fi, et cela évite une requête par vidéo regardée sur
 * une connexion chère.
 *
 * <p>La mutation est <strong>publique</strong> — un visiteur anonyme compte — donc la plus
 * exposée à la fraude aux vues. Trois garde-fous : quota par adresse, taille du lot bornée,
 * et une seule vue comptée par vidéo et par lot.
 */
@Service
public class ViewService {

    private static final Logger log = LoggerFactory.getLogger(ViewService.class);

    /** Au-delà, ce n'est plus une synchronisation hors-ligne mais un gonflage de compteur. */
    private static final int LOT_MAXIMUM = 200;

    /**
     * En deçà, on n'a pas regardé : le compteur mesurerait le défilement, pas l'audience.
     * Volontairement bas, les vidéos de la plateforme étant courtes.
     */
    private static final int DUREE_MINIMALE_MS = 2000;

    /** Une vue datée de plus loin est ignorée : hors partition utile, et invérifiable. */
    private static final Duration ANTERIORITE_MAXIMALE = Duration.ofDays(30);

    private final ViewEventRecorder recorder;
    private final VideoRepository videos;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties rateLimits;
    private final Clock clock;
    private final SeenVideos vues;

    public ViewService(ViewEventRecorder recorder, VideoRepository videos, RateLimiter rateLimiter,
                       RateLimitProperties rateLimits, Clock clock, SeenVideos vues) {
        this.recorder = recorder;
        this.videos = videos;
        this.rateLimiter = rateLimiter;
        this.rateLimits = rateLimits;
        this.clock = clock;
        this.vues = vues;
    }

    /**
     * @param viewerId utilisateur connecté, ou null pour un visiteur anonyme
     * @param clientIp adresse résolue, pour la limitation de débit
     */
    @Transactional
    public boolean record(List<ViewEventRecorder.ViewEvent> bruts, UUID viewerId, String clientIp) {
        if (bruts == null || bruts.isEmpty()) {
            return true;
        }
        if (bruts.size() > LOT_MAXIMUM) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Trop de visionnages envoyés d'un coup");
        }
        limiterLeDebit(clientIp);

        Instant maintenant = Instant.now(clock);
        Instant plusAncien = maintenant.minus(ANTERIORITE_MAXIMALE);

        // Une seule vue par vidéo et par lot : renvoyer cent fois la même n'en fait pas cent.
        Map<UUID, ViewEventRecorder.ViewEvent> parVideo = new LinkedHashMap<>();
        for (ViewEventRecorder.ViewEvent brut : bruts) {
            if (brut.videoId() == null || brut.watchMs() < DUREE_MINIMALE_MS) {
                continue;
            }
            Instant vu = brut.createdAt() == null ? maintenant : brut.createdAt();
            if (vu.isAfter(maintenant) || vu.isBefore(plusAncien)) {
                // Une date future viendrait d'une horloge d'appareil fausse, ou d'une tentative.
                vu = maintenant;
            }
            parVideo.putIfAbsent(brut.videoId(), new ViewEventRecorder.ViewEvent(
                    brut.videoId(), viewerId, brut.watchMs(), brut.completed(), brut.offline(), vu));
        }
        if (parVideo.isEmpty()) {
            return true;
        }

        recorder.recordBatch(List.copyOf(parVideo.values()));

        // Compteur dénormalisé mis à jour en même temps, une écriture par vidéo et non par
        // visionnage : la règle 4.2 interdit un COUNT(*) dans le fil.
        parVideo.keySet().forEach(videoId -> videos.addViewCount(videoId, 1));

        // Le visionnage est le seul signal fiable : c'est ici, et non au moment où le fil
        // renvoie une vidéo, qu'on sait qu'elle a été vue.
        vues.marquer(viewerId, parVideo.keySet());
        return true;
    }

    private void limiterLeDebit(String clientIp) {
        if (!rateLimits.enabled()) {
            return;
        }
        RateLimiter.Decision decision = rateLimiter.tryConsume(
                "views:" + IpKeys.address(clientIp), rateLimits.recordViewsPerIp());
        if (!decision.allowed()) {
            log.warn("Limite de visionnages atteinte pour {} ({} sur {})",
                    clientIp, decision.used(), decision.limit());
            throw ApiException.tooManyRequests(decision.retryAfter());
        }
    }
}
