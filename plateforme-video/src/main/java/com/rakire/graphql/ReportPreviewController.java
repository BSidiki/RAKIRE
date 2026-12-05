package com.rakire.graphql;

import com.rakire.domain.enums.TargetType;
import com.rakire.domain.live.LiveStream;
import com.rakire.domain.messaging.Message;
import com.rakire.domain.moderation.Report;
import com.rakire.domain.sound.Sound;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Comment;
import com.rakire.domain.video.Video;
import com.rakire.repository.CommentRepository;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.repository.MessageRepository;
import com.rakire.repository.SoundRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.storage.ObjectStorage;
import com.rakire.storage.StorageProperties;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Ce qui a été signalé, montré au modérateur.
 *
 * <p>Un signalement ne portait que le type et l'identifiant de sa cible : pour trancher, il
 * fallait aller chercher le contenu ailleurs — et ce n'était pas toujours possible, une
 * vidéo déjà masquée ou un message privé n'étant lisibles par aucune requête publique.
 *
 * <p>Réservé aux modérateurs, comme toute la file (`reportsQueue`). Chargé <strong>par
 * lots</strong>, groupé par type de cible : une page de vingt signalements coûte une
 * requête par type présent, pas une par signalement (R6).
 *
 * <p>Pour un message privé, seul <strong>le message signalé</strong> est montré, jamais la
 * conversation qui l'entoure : la personne qui signale partage ce message-là, pas le reste
 * de l'échange (R41). L'auteur du signalement, lui, n'apparaît nulle part.
 *
 * <p>Duels et événements n'ont pas d'aperçu ici : ils ont leurs propres écrans, que
 * l'application ouvre à partir de l'identifiant.
 */
@Controller
public class ReportPreviewController {

    /** Type GraphQL ReportPreview. */
    public record ReportPreview(boolean exists, String text, User author, String imageUrl,
                                Video video, String status) {

        static ReportPreview disparu() {
            return new ReportPreview(false, null, null, null, null, null);
        }
    }

    private final VideoRepository videos;
    private final CommentRepository comments;
    private final MessageRepository messages;
    private final SoundRepository sounds;
    private final LiveStreamRepository lives;
    private final UserRepository users;
    private final ObjectStorage storage;
    private final StorageProperties storageProperties;

    public ReportPreviewController(VideoRepository videos, CommentRepository comments,
                                   MessageRepository messages, SoundRepository sounds,
                                   LiveStreamRepository lives, UserRepository users,
                                   ObjectStorage storage, StorageProperties storageProperties) {
        this.videos = videos;
        this.comments = comments;
        this.messages = messages;
        this.sounds = sounds;
        this.lives = lives;
        this.users = users;
        this.storage = storage;
        this.storageProperties = storageProperties;
    }

    @BatchMapping(typeName = "Report", field = "preview")
    @Transactional(readOnly = true)
    public Map<Report, ReportPreview> preview(List<Report> signalements) {
        Map<TargetType, Set<UUID>> parType = signalements.stream().collect(Collectors.groupingBy(
                Report::getTargetType,
                Collectors.mapping(Report::getTargetId, Collectors.toSet())));

        // Chaque type chargé en une fois. Les auteurs sont relevés au passage, par leur seul
        // identifiant (lire l'id d'un mandataire ne le charge pas), puis chargés ensemble.
        Map<UUID, Video> lesVideos = charger(parType.get(TargetType.VIDEO), videos::findAllById, Video::getId);
        Map<UUID, Comment> lesCommentaires = charger(parType.get(TargetType.COMMENT), comments::findAllById, Comment::getId);
        Map<UUID, Message> lesMessages = charger(parType.get(TargetType.MESSAGE), messages::findAllById, Message::getId);
        Map<UUID, Sound> lesSons = charger(parType.get(TargetType.SOUND), sounds::findAllById, Sound::getId);
        Map<UUID, LiveStream> lesDirects = charger(parType.get(TargetType.LIVE), lives::findAllById, LiveStream::getId);

        Set<UUID> auteurs = new java.util.HashSet<>();
        lesVideos.values().forEach(v -> auteurs.add(v.getAuthor().getId()));
        lesCommentaires.values().forEach(c -> auteurs.add(c.getUser().getId()));
        lesMessages.values().forEach(m -> auteurs.add(m.getSender().getId()));
        lesSons.values().forEach(s -> { if (s.getOwner() != null) auteurs.add(s.getOwner().getId()); });
        lesDirects.values().forEach(l -> auteurs.add(l.getHost().getId()));
        if (parType.containsKey(TargetType.USER)) auteurs.addAll(parType.get(TargetType.USER));
        Map<UUID, User> lesAuteurs = charger(auteurs, users::findAllById, User::getId);

        Map<Report, ReportPreview> resultat = new IdentityHashMap<>();
        for (Report r : signalements) {
            UUID id = r.getTargetId();
            ReportPreview apercu = switch (r.getTargetType()) {
                case VIDEO -> {
                    Video v = lesVideos.get(id);
                    yield v == null ? ReportPreview.disparu() : new ReportPreview(true,
                            v.getCaption(), lesAuteurs.get(v.getAuthor().getId()), null, v,
                            v.getStatus().name());
                }
                case COMMENT -> {
                    Comment c = lesCommentaires.get(id);
                    yield c == null ? ReportPreview.disparu() : new ReportPreview(true,
                            c.getContent(), lesAuteurs.get(c.getUser().getId()), null, null,
                            c.getStatus().name());
                }
                case MESSAGE -> {
                    Message m = lesMessages.get(id);
                    yield m == null ? ReportPreview.disparu() : new ReportPreview(true,
                            m.getContent(), lesAuteurs.get(m.getSender().getId()),
                            imageDuMessage(m), null, m.getStatus().name());
                }
                case SOUND -> {
                    Sound s = lesSons.get(id);
                    yield s == null ? ReportPreview.disparu() : new ReportPreview(true,
                            s.getTitle(),
                            s.getOwner() == null ? null : lesAuteurs.get(s.getOwner().getId()),
                            null, null, s.getStatus().name());
                }
                case LIVE -> {
                    LiveStream l = lesDirects.get(id);
                    yield l == null ? ReportPreview.disparu() : new ReportPreview(true,
                            l.getTitle(), lesAuteurs.get(l.getHost().getId()), null, null,
                            l.getStatus().name());
                }
                case USER -> {
                    User u = lesAuteurs.get(id);
                    yield u == null ? ReportPreview.disparu() : new ReportPreview(true,
                            u.getBio(), u, null, null, u.getStatus().name());
                }
                // Duels et événements s'ouvrent dans leurs propres écrans.
                default -> new ReportPreview(true, null, null, null, null, null);
            };
            resultat.put(r, apercu);
        }
        return resultat;
    }

    /** La photo d'un message, par une URL signée à durée courte : elle reste privée (R32). */
    private String imageDuMessage(Message m) {
        return m.getMediaKey() == null ? null : storage.presignGet(
                storageProperties.uploadsBucket(), m.getMediaKey(),
                storageProperties.playbackTtl()).toString();
    }

    private static <T> Map<UUID, T> charger(Collection<UUID> ids,
                                            Function<Collection<UUID>, ? extends Iterable<T>> lecteur,
                                            Function<T, UUID> cle) {
        Map<UUID, T> resultat = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return resultat;
        }
        for (T t : lecteur.apply(ids)) {
            resultat.put(cle.apply(t), t);
        }
        return resultat;
    }
}
