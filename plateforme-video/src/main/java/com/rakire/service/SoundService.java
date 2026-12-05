package com.rakire.service;

import com.rakire.domain.enums.ContentStatus;
import com.rakire.domain.enums.SoundSource;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.SoundRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Sons réutilisables : tendances, recherche, et le son original extrait de chaque vidéo. */
@Service
public class SoundService {

    /** Longueur maximale du titre, alignée sur la colonne. */
    private static final int TITRE_MAX = 120;

    private final SoundRepository sounds;

    public SoundService(SoundRepository sounds) {
        this.sounds = sounds;
    }

    public record Page(List<Sound> items, String nextCursor, boolean hasMore) {}

    /** Position dans un classement par reprises : le compteur et l'identifiant. */
    public record UseCursor(int useCount, UUID id) {}

    /**
     * Crée le son original d'une vidéo, tel qu'il sera proposé à la reprise.
     *
     * <p>Le titre reprend l'identifiant public de l'auteur plutôt que la légende : une
     * légende est souvent longue, parfois vide, et change quand l'auteur la modifie, alors
     * que le son garde son nom une fois repris par d'autres.
     *
     * @param audioKey clé du fichier déjà déposé dans le stockage par le worker
     */
    @Transactional
    public Sound creerSonOriginal(Video video, String audioKey, int durationMs) {
        User auteur = video.getAuthor();
        Sound son = new Sound();
        son.setOwner(auteur);
        son.setTitle(titreOriginal(auteur));
        son.setArtistName(auteur.getDisplayName());
        son.setAudioKey(audioKey);
        son.setDurationMs(durationMs);
        son.setSource(SoundSource.ORIGINAL);
        // La vidéo d'origine compte comme première reprise : c'est elle qui le fait
        // entendre, et un son à zéro n'apparaîtrait jamais dans les tendances.
        son.setUseCount(1);
        return sounds.save(son);
    }

    @Transactional(readOnly = true)
    public Sound parId(UUID id) {
        return sounds.findById(id)
                .filter(s -> s.getStatus() == ContentStatus.VISIBLE)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public Page tendances(UseCursor curseur, int taille) {
        PageRequest page = PageRequest.of(0, taille + 1);
        return paginer(curseur == null
                ? sounds.trendingFirst(ContentStatus.VISIBLE, page)
                : sounds.trendingAfter(ContentStatus.VISIBLE, curseur.useCount(), curseur.id(), page),
                taille);
    }

    @Transactional(readOnly = true)
    public Page rechercher(String terme, UseCursor curseur, int taille) {
        String prefixe = terme == null ? "" : terme.trim().toLowerCase(Locale.ROOT) + "%";
        if (prefixe.length() <= 1) {
            // Un terme vide ramènerait toute la table : mieux vaut ne rien renvoyer que
            // de faire passer un parcours complet pour une recherche.
            return new Page(List.of(), null, false);
        }
        PageRequest page = PageRequest.of(0, taille + 1);
        return paginer(curseur == null
                ? sounds.searchFirst(prefixe, ContentStatus.VISIBLE, page)
                : sounds.searchAfter(prefixe, ContentStatus.VISIBLE,
                        curseur.useCount(), curseur.id(), page),
                taille);
    }

    /**
     * Renomme un son.
     *
     * <p>Réservé au propriétaire, et aux seuls sons originaux : le titre d'un morceau sous
     * licence ou fourni par un artiste partenaire vient du contrat, pas de l'application.
     */
    @Transactional
    public Sound renommer(UUID moi, UUID soundId, String titre) {
        Sound son = sounds.findById(soundId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Ce son est introuvable"));

        if (son.getOwner() == null || !son.getOwner().getId().equals(moi)) {
            // Même code qu'un son inexistant : ne pas révéler qui possède quoi.
            throw new ApiException(ErrorCode.NOT_FOUND, "Ce son est introuvable");
        }
        if (son.getSource() != SoundSource.ORIGINAL) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Seul un son original peut être renommé");
        }

        String propre = titre == null ? "" : titre.trim();
        if (propre.isEmpty() || propre.length() > TITRE_MAX) {
            throw new ApiException(ErrorCode.VALIDATION,
                    "Le titre doit faire entre 1 et " + TITRE_MAX + " caractères");
        }
        son.setTitle(propre);
        return son;
    }

    /** Une reprise de plus, ou de moins quand une vidéo est retirée. */
    @Transactional
    public void ajusterReprises(UUID soundId, int delta) {
        if (soundId != null) {
            sounds.addUseCount(soundId, delta);
        }
    }

    private static String titreOriginal(User auteur) {
        return tronquer("Son original de " + auteur.getUsername());
    }

    private static String tronquer(String titre) {
        return titre.length() <= TITRE_MAX ? titre : titre.substring(0, TITRE_MAX);
    }

    private static Page paginer(List<Sound> trouves, int taille) {
        boolean encore = trouves.size() > taille;
        List<Sound> items = encore ? trouves.subList(0, taille) : trouves;
        if (items.isEmpty()) {
            return new Page(List.of(), null, false);
        }
        Sound dernier = items.get(items.size() - 1);
        String suivant = encore
                ? com.rakire.graphql.Cursors.encode(dernier.getUseCount(), dernier.getId())
                : null;
        return new Page(List.copyOf(items), suivant, encore);
    }
}
