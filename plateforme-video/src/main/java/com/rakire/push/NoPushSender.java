package com.rakire.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Aucun fournisseur branché : rien n'est envoyé.
 *
 * <p>Contrairement à {@code UnconfiguredSmsSender}, qui échoue volontairement, celui-ci se
 * tait. Un SMS d'authentification non envoyé empêche de se connecter et doit se voir ; un
 * push manqué ne fait perdre qu'un rappel, et faire échouer l'application faute de clé
 * Firebase serait une régression pour une fonction d'agrément.
 */
@Component
@Profile("!fcm")
public class NoPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(NoPushSender.class);

    @Override
    public List<String> send(List<String> jetons, PushMessage message) {
        log.debug("Aucun fournisseur push configuré : {} appareil(s) non prévenu(s)", jetons.size());
        return List.of();
    }
}
