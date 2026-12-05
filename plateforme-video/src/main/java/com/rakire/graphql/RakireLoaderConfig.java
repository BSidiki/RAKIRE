package com.rakire.graphql;

import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.rakire.RakireVote;
import com.rakire.domain.video.Video;
import com.rakire.repository.RakireAllianceRepository;
import com.rakire.repository.RakireVoteRepository;
import com.rakire.repository.VideoRepository;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.BatchLoaderRegistry;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Chargement par lots des champs d'un duel.
 *
 * <p>Toutes les relations de {@code RakireDuel} sont paresseuses et {@code open-in-view}
 * est désactivé : chacune doit être rechargée explicitement. Une par une, la liste des
 * duels en cours coûterait six requêtes par duel (R6).
 */
@Configuration
public class RakireLoaderConfig {

    public static final String ALLIANCES = "alliancesById";
    public static final String VIDEOS = "videosById";
    public static final String MON_VOTE = "duelMyVote";

    /** Clé : le spectateur et le duel. Le spectateur est constant sur une requête. */
    public record VoteKey(UUID viewerId, UUID duelId) {}

    public RakireLoaderConfig(BatchLoaderRegistry registry,
                              RakireAllianceRepository alliances,
                              VideoRepository videos,
                              RakireVoteRepository votes) {

        registry.forTypePair(Integer.class, RakireAlliance.class)
                .withName(ALLIANCES)
                .registerMappedBatchLoader((ids, env) -> Mono.fromCallable(() ->
                        alliances.findWithGroups(ids).stream()
                                .collect(Collectors.toMap(RakireAlliance::getId, Function.identity()))));

        registry.forTypePair(UUID.class, Video.class)
                .withName(VIDEOS)
                .registerMappedBatchLoader((ids, env) -> Mono.fromCallable(() -> {
                    Map<UUID, Video> parId = new LinkedHashMap<>();
                    videos.findAllById(ids).forEach(v -> parId.put(v.getId(), v));
                    return parId;
                }));

        registry.forTypePair(VoteKey.class, UUID.class)
                .withName(MON_VOTE)
                .registerMappedBatchLoader((cles, env) -> Mono.fromCallable(() -> chargerVotes(cles, votes)));
    }

    /**
     * Pour chaque couple (spectateur, duel), l'identifiant de celui pour qui il a voté.
     *
     * <p>Une requête par spectateur, et non par duel : sur une page de duels, le spectateur
     * est le même partout.
     */
    private static Map<VoteKey, UUID> chargerVotes(Set<VoteKey> cles, RakireVoteRepository votes) {
        Map<VoteKey, UUID> resultat = new HashMap<>();
        Map<UUID, Set<UUID>> duelsParSpectateur = new LinkedHashMap<>();

        for (VoteKey cle : cles) {
            if (cle.viewerId() != null) {
                duelsParSpectateur.computeIfAbsent(cle.viewerId(), k -> new HashSet<>()).add(cle.duelId());
            }
            // Un visiteur anonyme n'a voté nulle part : la clé reste absente du résultat,
            // ce que le DataLoader traduit par null.
        }

        duelsParSpectateur.forEach((spectateur, duelIds) -> {
            for (RakireVote vote : votes.findByIdVoterIdAndIdDuelIdIn(spectateur, duelIds)) {
                resultat.put(new VoteKey(spectateur, vote.getId().getDuelId()), vote.getVotedForId());
            }
        });
        return resultat;
    }
}
