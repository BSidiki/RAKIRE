package com.rakire.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Objects;

/**
 * Destinations autorisées pour les SMS.
 *
 * <p>Restreindre les pays est la protection la plus efficace contre la fraude au SMS
 * surtaxé : un attaquant qui ferait envoyer des codes vers des numéros à tarification
 * spéciale à l'étranger transformerait l'inscription en source de revenus. La plateforme
 * ne dessert que le Burkina Faso au lancement, donc la liste par défaut se limite à +226.
 */
@ConfigurationProperties(prefix = "app.sms")
public record SmsProperties(List<String> allowedPrefixes) {

    public SmsProperties {
        Objects.requireNonNull(allowedPrefixes, "Propriété manquante : app.sms.allowed-prefixes");
        if (allowedPrefixes.isEmpty()) {
            throw new IllegalStateException(
                    "app.sms.allowed-prefixes est vide : aucun SMS ne pourrait être envoyé");
        }
    }

    /** Le numéro, déjà normalisé en E.164, correspond-il à une destination autorisée ? */
    public boolean allows(String phoneE164) {
        return phoneE164 != null && allowedPrefixes.stream().anyMatch(phoneE164::startsWith);
    }
}
