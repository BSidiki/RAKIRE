package com.rakire.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Hors profil "dev", tant qu'aucun vrai fournisseur n'est branché, l'envoi échoue
 * volontairement : on ne veut jamais de codes OTP écrits dans des logs de production.
 * À remplacer par l'implémentation du fournisseur SMS retenu.
 */
@Component
@Profile("!dev & !twilio")
public class UnconfiguredSmsSender implements SmsSender {

    @Override
    public void send(String phoneE164, String message) {
        throw new UnsupportedOperationException("Aucun fournisseur SMS configuré");
    }
}
