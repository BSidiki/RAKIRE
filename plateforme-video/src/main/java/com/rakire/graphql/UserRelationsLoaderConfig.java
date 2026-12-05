package com.rakire.graphql;

import com.rakire.domain.common.City;
import com.rakire.domain.user.User;
import com.rakire.repository.CityRepository;
import com.rakire.repository.FollowRepository;
import com.rakire.repository.UserRepository;
import com.rakire.repository.UserBlockRepository;
import com.rakire.service.UserRelations;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.BatchLoaderRegistry;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Chargement par lots des champs qui dépendraient sinon d'une requête par utilisateur
 * affiché.
 *
 * <p>C'est la réponse à R6 : sans cela, un fil de dix vidéos déclencherait trente requêtes
 * supplémentaires rien que pour {@code isFollowedByMe}, {@code followsMe} et
 * {@code canMessage}. Le nombre de requêtes devient constant par page, et non
 * proportionnel à son contenu — ce qui compte d'autant plus sur les connexions lentes que
 * vise le produit.
 *
 * <p>Le visiteur fait partie de la clé plutôt que d'être lu dans le contexte : le
 * regroupement est alors naturel, sans plomberie pour transporter le contexte jusqu'au
 * chargeur.
 */
@Configuration
public class UserRelationsLoaderConfig {

    public static final String RELATIONS = "userRelations";
    public static final String CITIES = "userCities";
    public static final String USERS = "usersById";

    public UserRelationsLoaderConfig(BatchLoaderRegistry registry,
                                     FollowRepository follows,
                                     UserBlockRepository blocks,
                                     CityRepository cities,
                                     UserRepository users) {

        registry.forTypePair(UserRelations.Key.class, UserRelations.class)
                .withName(RELATIONS)
                .registerMappedBatchLoader((cles, env) ->
                        Mono.fromCallable(() -> chargerRelations(cles, follows, blocks)));

        registry.forTypePair(Integer.class, City.class)
                .withName(CITIES)
                .registerMappedBatchLoader((ids, env) ->
                        Mono.fromCallable(() -> chargerVilles(ids, cities)));

        // Sert surtout à charger le visiteur connecté. Il est demandé une fois par profil
        // affiché, mais toujours avec la même clé : le cache du DataLoader ramène le tout
        // à une seule requête par requête GraphQL.
        registry.forTypePair(UUID.class, User.class)
                .withName(USERS)
                .registerMappedBatchLoader((ids, env) ->
                        Mono.fromCallable(() -> chargerUtilisateurs(ids, users)));
    }

    private static Map<UUID, User> chargerUtilisateurs(Set<UUID> ids, UserRepository users) {
        Map<UUID, User> parId = new HashMap<>();
        users.findAllById(ids).forEach(u -> parId.put(u.getId(), u));
        return parId;
    }

    /**
     * Trois requêtes par visiteur et par page — abonnements sortants, entrants, blocages —
     * quel que soit le nombre de profils affichés.
     */
    private static Map<UserRelations.Key, UserRelations> chargerRelations(
            Set<UserRelations.Key> cles, FollowRepository follows, UserBlockRepository blocks) {

        Map<UserRelations.Key, UserRelations> resultat = new HashMap<>();

        // En pratique un seul visiteur par requête, mais le regroupement reste correct
        // si un jour plusieurs contextes cohabitent.
        Map<UUID, Set<UUID>> ciblesParVisiteur = new LinkedHashMap<>();
        for (UserRelations.Key cle : cles) {
            if (cle.viewerId() == null || cle.viewerId().equals(cle.targetId())) {
                resultat.put(cle, UserRelations.AUCUNE);
            } else {
                ciblesParVisiteur.computeIfAbsent(cle.viewerId(), k -> new HashSet<>()).add(cle.targetId());
            }
        }

        ciblesParVisiteur.forEach((visiteur, cibles) -> {
            Set<UUID> suivis = new HashSet<>(follows.findFolloweesAmong(visiteur, cibles));
            Set<UUID> abonnes = new HashSet<>(follows.findFollowersAmong(visiteur, cibles));
            Set<UUID> bloques = new HashSet<>(blocks.findBlockedEitherWayAmong(visiteur, cibles));

            for (UUID cible : cibles) {
                resultat.put(new UserRelations.Key(visiteur, cible), new UserRelations(
                        suivis.contains(cible), abonnes.contains(cible), bloques.contains(cible)));
            }
        });

        return resultat;
    }

    private static Map<Integer, City> chargerVilles(Set<Integer> ids, CityRepository cities) {
        List<City> trouvees = cities.findAllById(ids);
        Map<Integer, City> parId = new HashMap<>();
        trouvees.forEach(ville -> parId.put(ville.getId(), ville));
        return parId;
    }
}
