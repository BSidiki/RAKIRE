package com.rakire.media;

import com.rakire.domain.enums.VideoRejectionReason;
import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.UserRepository;
import com.rakire.repository.VideoRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Un refus du traitement porte son motif : c'est ce que l'auteur verra.
 *
 * <p>Le transcodeur est remplacé : seule compte ici la décision prise d'après ce que
 * {@code probe} rapporte, pas ffmpeg lui-même (couvert par {@code FfmpegTranscoderTest}).
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class VideoRejectionTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @MockitoBean
    Transcoder transcoder;

    @Autowired
    VideoProcessingJob traitement;

    @Autowired
    VideoRepository videos;

    @Autowired
    UserRepository users;

    @Test
    @DisplayName("Une vidéo trop longue est refusée avec le motif TOO_LONG")
    void tropLongue() {
        // Le cas réel : « Wajou », 4 min 01, pour un maximum de 3 minutes.
        when(transcoder.probe(any())).thenReturn(
                new MediaInfo(Duration.ofSeconds(241), 426, 238, "h264", "aac", true));

        assertThat(traiter()).isEqualTo(VideoRejectionReason.TOO_LONG);
    }

    @Test
    @DisplayName("Un fichier sans image est refusé avec le motif NO_VIDEO_STREAM")
    void sansImage() {
        when(transcoder.probe(any())).thenReturn(
                new MediaInfo(Duration.ofSeconds(20), 0, 0, null, "aac", false));

        assertThat(traiter()).isEqualTo(VideoRejectionReason.NO_VIDEO_STREAM);
    }

    @Test
    @DisplayName("Un échec du transcodage est refusé avec le motif PROCESSING_FAILED")
    void echec() {
        when(transcoder.probe(any())).thenThrow(new IllegalStateException("ffprobe a échoué"));

        assertThat(traiter()).isEqualTo(VideoRejectionReason.PROCESSING_FAILED);
    }

    private VideoRejectionReason traiter() {
        User auteur = TestUsers.active(users);
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PROCESSING);
        v.setVisibility(VideoVisibility.PUBLIC);
        UUID id = videos.save(v).getId();

        traitement.traiterUneVideo(id);

        Video apres = videos.findById(id).orElseThrow();
        assertThat(apres.getStatus()).isEqualTo(VideoStatus.REJECTED);
        return apres.getRejectionReason();
    }
}
