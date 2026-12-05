package com.rakire.service;

import com.rakire.domain.enums.RemixType;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Hashtag;
import com.rakire.domain.video.Video;
import com.rakire.domain.video.VideoHashtag;
import com.rakire.domain.video.VideoHashtagId;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.EventRepository;
import com.rakire.repository.HashtagRepository;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoHashtagRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.storage.UploadService;
import com.rakire.storage.UploadUsage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Cycle de vie d'une vidéo, de sa déclaration à sa suppression.
 *
 * <p>Le fichier lui-même n'est pas passé ici : l'application l'a déjà envoyé au stockage via
 * une URL signée, et ne transmet que la clé obtenue. Cette clé est revérifiée — existence,
 * appartenance, taille réelle — avant toute création.
 */
@Service
public class VideoService {

    private final VideoRepository videos;
    private final UserRepository users;
    private final SoundRepository sounds;
    private final HashtagRepository hashtags;
    private final VideoHashtagRepository videoHashtags;
    private final EventRepository events;
    private final UploadService uploads;
    private final SoundService soundService;

    public VideoService(VideoRepository videos, UserRepository users, SoundRepository sounds,
                        HashtagRepository hashtags, VideoHashtagRepository videoHashtags,
                        EventRepository events, UploadService uploads, SoundService soundService) {
        this.videos = videos;
        this.users = users;
        this.sounds = sounds;
        this.hashtags = hashtags;
        this.videoHashtags = videoHashtags;
        this.events = events;
        this.uploads = uploads;
        this.soundService = soundService;
    }

    /**
     * Déclare une vidéo à partir d'un fichier déjà envoyé.
     *
     * <p>Elle naît en {@link VideoStatus#PROCESSING} : rien n'est publié avant que le
     * transcodage n'ait produit les qualités de lecture. Le fichier brut reste dans le bucket
     * privé et n'est jamais servi tel quel.
     */
    @Transactional
    public Video create(UUID auteurId, String objectKey, String caption, VideoVisibility visibility,
                        String language, UUID soundId, Integer soundStartMs, UUID parentVideoId,
                        RemixType remix, UUID eventId, List<String> hashtagsFournis) {

        uploads.verifyOwnedObject(auteurId, UploadUsage.VIDEO, objectKey);

        User auteur = users.findById(auteurId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce compte est introuvable"));

        Video video = new Video();
        video.setAuthor(auteur);
        video.setOriginalKey(objectKey);
        video.setStatus(VideoStatus.PROCESSING);
        video.setVisibility(visibility == null ? VideoVisibility.PUBLIC : visibility);
        video.setCaption(nettoyerLegende(caption));
        video.setLanguage(language == null || language.isBlank() ? auteur.getLanguage() : language.trim());
        video.setCity(auteur.getCity());

        if (soundId != null) {
            video.setSound(sounds.findById(soundId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce son est introuvable")));
            video.setSoundStartMs(soundStartMs == null || soundStartMs < 0 ? 0 : soundStartMs);
            // Compteur dénormalisé : c'est lui qui classe les tendances, jamais un COUNT(*).
            soundService.ajusterReprises(soundId, 1);
        }

        // La contrainte CHECK de la base exige que les deux aillent ensemble : une réponse
        // sans vidéo d'origine, ou une origine sans type de remix, n'a pas de sens.
        if ((parentVideoId == null) != (remix == null)) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Une réponse doit indiquer à la fois la vidéo d'origine et son type");
        }
        if (parentVideoId != null) {
            Video parent = videos.findById(parentVideoId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Vidéo d'origine introuvable"));
            if (parent.getVisibility() != VideoVisibility.PUBLIC) {
                // Répondre à une vidéo non publique la rendrait indirectement visible.
                throw new ApiException(ErrorCode.FORBIDDEN, "Cette vidéo n'accepte pas de réponse");
            }
            video.setParentVideo(parent);
            video.setRemix(remix);
        }

        if (eventId != null) {
            video.setEvent(events.findById(eventId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cet événement est introuvable")));
        }

        videos.save(video);
        rattacherLesHashtags(video, hashtagsFournis, caption);
        return video;
    }

    @Transactional
    public Video update(UUID auteurId, UUID videoId, String caption, VideoVisibility visibility,
                        List<String> hashtagsFournis) {
        Video video = mienne(auteurId, videoId);

        if (caption != null) {
            video.setCaption(nettoyerLegende(caption));
        }
        if (visibility != null) {
            video.setVisibility(visibility);
        }
        if (hashtagsFournis != null || caption != null) {
            videoHashtags.deleteByIdVideoId(videoId);
            rattacherLesHashtags(video, hashtagsFournis, caption == null ? video.getCaption() : caption);
        }
        return video;
    }

    /**
     * Retire la vidéo sans effacer la ligne : signalements, cadeaux reçus et écritures du
     * grand livre y font référence, et le grand livre est en ajout seul (règle 4.3).
     */
    @Transactional
    public boolean delete(UUID auteurId, UUID videoId) {
        Video video = mienne(auteurId, videoId);
        if (video.getStatus() == VideoStatus.REMOVED) {
            // Idempotent : un second appel ne doit pas décompter une reprise de plus.
            return true;
        }
        video.setStatus(VideoStatus.REMOVED);
        if (video.getSound() != null) {
            soundService.ajusterReprises(video.getSound().getId(), -1);
        }
        return true;
    }

    /** Vidéo visible par ce lecteur, en tenant compte de sa visibilité. */
    @Transactional(readOnly = true)
    public Video lisiblePar(UUID lecteurId, UUID videoId) {
        return videos.findById(videoId).filter(v -> estLisible(v, lecteurId)).orElse(null);
    }

    /**
     * Une vidéo retirée ou en cours de traitement n'est visible que de son auteur ; une vidéo
     * privée également ; une vidéo réservée aux abonnés exige un abonnement — ce dernier point
     * est délégué à l'appelant, qui dispose du chargeur de relations.
     */
    public boolean estLisible(Video video, UUID lecteurId) {
        boolean auteur = lecteurId != null && video.getAuthor().getId().equals(lecteurId);
        if (auteur) {
            return true;
        }
        if (video.getStatus() != VideoStatus.PUBLISHED) {
            return false;
        }
        return video.getVisibility() != VideoVisibility.PRIVATE;
    }

    private Video mienne(UUID auteurId, UUID videoId) {
        Video video = videos.findById(videoId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Cette vidéo est introuvable"));
        if (!video.getAuthor().getId().equals(auteurId)) {
            // Ne pas distinguer « pas à vous » de « inexistante » : inutile de confirmer
            // l'existence d'une vidéo à qui n'y a pas accès.
            throw new ApiException(ErrorCode.NOT_FOUND, "Cette vidéo est introuvable");
        }
        return video;
    }

    private void rattacherLesHashtags(Video video, List<String> fournis, String caption) {
        List<String> tags = fournis != null && !fournis.isEmpty()
                ? Hashtags.nettoyer(fournis)
                : Hashtags.extraireDe(caption);

        for (String tag : tags) {
            Hashtag hashtag = hashtags.findByTag(tag).orElseGet(() -> hashtags.save(new Hashtag(tag)));
            videoHashtags.save(new VideoHashtag(new VideoHashtagId(video.getId(), hashtag.getId())));
        }
    }

    private static String nettoyerLegende(String caption) {
        if (caption == null) {
            return null;
        }
        String valeur = caption.trim();
        if (valeur.length() > 500) {
            throw new ApiException(ErrorCode.VALIDATION, "La légende ne peut pas dépasser 500 caractères");
        }
        return valeur.isEmpty() ? null : valeur;
    }
}
