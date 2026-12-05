package com.rakire.support;

import com.rakire.domain.enums.VideoStatus;
import com.rakire.domain.enums.VideoVisibility;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireGroup;
import com.rakire.domain.user.User;
import com.rakire.domain.video.Video;
import com.rakire.repository.RakireAllianceRepository;
import com.rakire.repository.RakireGroupRepository;
import com.rakire.repository.VideoRepository;
import org.springframework.boot.test.context.TestComponent;

import java.util.UUID;

/**
 * Jeux d'essai pour les duels.
 *
 * <p>Les alliances sont créées ici et non tirées d'une migration : le catalogue réel est
 * une donnée culturelle, validée par des modérateurs locaux, et il n'a pas à être inventé
 * par un test. Les noms employés sont volontairement fictifs.
 */
@TestComponent
public class RakireFixtures {

    private final RakireGroupRepository groupes;
    private final RakireAllianceRepository alliances;
    private final VideoRepository videos;

    public RakireFixtures(RakireGroupRepository groupes, RakireAllianceRepository alliances,
                          VideoRepository videos) {
        this.groupes = groupes;
        this.alliances = alliances;
        this.videos = videos;
    }

    /** Une alliance entre deux groupes fictifs, distincte à chaque appel. */
    public RakireAlliance alliance() {
        RakireGroup a = groupe();
        RakireGroup b = groupe();
        RakireAlliance alliance = new RakireAlliance();
        // La base impose group_a_id < group_b_id pour éviter les doublons A-B / B-A.
        alliance.setGroupA(a.getId() < b.getId() ? a : b);
        alliance.setGroupB(a.getId() < b.getId() ? b : a);
        alliance.setDescription("Alliance d'essai");
        alliance.setActive(true);
        return alliances.save(alliance);
    }

    public Video videoPublique(User auteur) {
        return video(auteur, VideoVisibility.PUBLIC);
    }

    public Video video(User auteur, VideoVisibility visibilite) {
        Video v = new Video();
        v.setAuthor(auteur);
        v.setOriginalKey("uploads/" + auteur.getId() + "/video/" + UUID.randomUUID());
        v.setStatus(VideoStatus.PUBLISHED);
        v.setVisibility(visibilite);
        v.setPublishedAt(java.time.Instant.now());
        return videos.save(v);
    }

    private RakireGroup groupe() {
        RakireGroup groupe = new RakireGroup();
        groupe.setName("Groupe " + UUID.randomUUID());
        groupe.setCountryCode("BF");
        return groupes.save(groupe);
    }
}
