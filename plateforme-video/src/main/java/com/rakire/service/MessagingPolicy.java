package com.rakire.service;

import com.rakire.domain.user.User;
import com.rakire.security.AuthProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;

/**
 * Qui peut écrire à qui.
 *
 * <p>Deux règles se superposent, la plus stricte l'emportant :
 * <ol>
 *   <li><strong>Protection des mineurs</strong> — en dessous de
 *       {@code app.auth.min-messaging-age}, l'échange n'est possible qu'entre personnes
 *       qui se suivent mutuellement, quelle que soit la préférence du destinataire. Elle
 *       s'applique dès que <em>l'un des deux</em> est mineur : protéger le destinataire ne
 *       suffirait pas, un adulte pouvant tout autant être sollicité par un mineur.</li>
 *   <li><strong>Préférence du destinataire</strong> ({@code dmPolicy}) — NOBODY n'accepte
 *       personne, FOLLOWERS accepte ses abonnés, MUTUAL exige un abonnement réciproque.</li>
 * </ol>
 *
 * <p>Un blocage, dans un sens comme dans l'autre, ferme l'échange avant tout le reste.
 *
 * <p>Isolée dans sa propre classe parce que cette matrice se teste exhaustivement et sans
 * base de données, alors qu'elle serait noyée dans un contrôleur.
 */
@Component
public class MessagingPolicy {

    private final int ageMinimum;
    private final Clock clock;

    public MessagingPolicy(AuthProperties properties, Clock clock) {
        this.ageMinimum = properties.minMessagingAge();
        this.clock = clock;
    }

    /**
     * @param viewer    l'utilisateur connecté, null pour un visiteur anonyme
     * @param target    le profil consulté
     * @param relations relations entre les deux, déjà chargées par lots
     */
    public boolean canMessage(User viewer, User target, UserRelations relations) {
        if (viewer == null || target == null) {
            return false;
        }
        if (viewer.getId().equals(target.getId())) {
            return false;
        }
        if (relations.blockedEitherWay()) {
            return false;
        }
        if (age(viewer) < ageMinimum || age(target) < ageMinimum) {
            return relations.mutual();
        }
        return switch (target.getDmPolicy()) {
            case NOBODY -> false;
            case MUTUAL -> relations.mutual();
            case FOLLOWERS -> relations.followedByMe();
        };
    }

    /**
     * Âge calculé sur l'horloge injectée, en UTC comme la base — et non sur le fuseau du
     * serveur, qui décalerait le résultat d'un jour autour d'un anniversaire (R10).
     */
    private int age(User user) {
        return Period.between(user.getBirthDate(), LocalDate.now(clock)).getYears();
    }
}
