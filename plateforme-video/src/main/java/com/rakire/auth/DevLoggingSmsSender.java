package com.rakire.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Développement uniquement : écrit le SMS, donc le code OTP, dans les journaux.
 *
 * <p>Le profil {@code twilio} le désactive : quand un vrai fournisseur est branché,
 * on veut de vrais SMS, et surtout aucun code en clair dans les journaux.
 */
@Component
@Profile("dev & !twilio")
public class DevLoggingSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(DevLoggingSmsSender.class);

    @Override
    public void send(String phoneE164, String message) {
        log.warn("[DEV] SMS vers {} : {}", phoneE164, message);
    }
}
