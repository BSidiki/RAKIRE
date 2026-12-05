package com.rakire.graphql;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.VideoRepository;
import com.rakire.security.SubscriptionAuthorizer;
import com.rakire.service.VideoStatusPublisher;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.UUID;

/**
 * Suivi du traitement d'une de mes vidéos : publiée, ou refusée et pourquoi.
 *
 * <p>Sans cet abonnement, l'application attendait une nouvelle qui ne venait jamais, et
 * finissait par annoncer « publiée » une vidéo que le serveur avait refusée.
 *
 * <p>Réservé à l'auteur : le droit est contrôlé par {@link SubscriptionAuthorizer} (règle
 * 4.4), puis l'appartenance de la vidéo. Une vidéo d'autrui répond comme une vidéo
 * inexistante, pour ne rien apprendre à qui sonde des identifiants.
 *
 * <p>Le flux commence par <strong>l'état courant</strong> : un refus immédiat (vidéo trop
 * longue, détectée en quelques secondes) peut survenir avant l'ouverture de l'abonnement,
 * et serait sinon perdu.
 */
@Controller
public class VideoSubscriptionController {

    private final VideoStatusPublisher statuts;
    private final VideoRepository videos;
    private final SubscriptionAuthorizer authorizer;

    public VideoSubscriptionController(VideoStatusPublisher statuts, VideoRepository videos,
                                       SubscriptionAuthorizer authorizer) {
        this.statuts = statuts;
        this.videos = videos;
        this.authorizer = authorizer;
    }

    @SubscriptionMapping
    public Flux<Video> videoStatusChanged(@Argument UUID videoId, @AuthenticationPrincipal Jwt jwt) {
        return authorizer.requireUser(jwt)
                .flatMap(moi -> charger(videoId)
                        .filter(v -> v.getAuthor().getId().equals(moi))
                        .switchIfEmpty(Mono.error(new ApiException(ErrorCode.NOT_FOUND,
                                "Cette vidéo est introuvable"))))
                .flatMapMany(actuelle -> Flux.concat(
                        Flux.just(actuelle),
                        statuts.forVideo(videoId).concatMap(id -> charger(id))))
                .filter(VideoSubscriptionController::montrable);
    }

    /** Lecture en base, hors du fil réactif : JDBC est bloquant. */
    private Mono<Video> charger(UUID videoId) {
        return Mono.fromCallable(() -> videos.findById(videoId).orElse(null))
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Ce que l'auteur peut apprendre par ce canal : traitement en cours, publication, ou refus
     * <strong>technique</strong> (avec motif). Un masquage par la modération partage le
     * statut {@code REJECTED} mais sans motif : il ne passe pas par ici.
     */
    private static boolean montrable(Video video) {
        return switch (video.getStatus()) {
            case PROCESSING, PUBLISHED -> true;
            case REJECTED -> video.getRejectionReason() != null;
            default -> false;
        };
    }
}
