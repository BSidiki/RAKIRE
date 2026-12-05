package com.rakire.auth;

import java.time.LocalDate;

/** Correspond à l'input GraphQL RegistrationInput. */
public record RegistrationInput(
        String username,
        String displayName,
        LocalDate birthDate,
        String countryCode,
        Integer cityId,
        String language
) {
}
