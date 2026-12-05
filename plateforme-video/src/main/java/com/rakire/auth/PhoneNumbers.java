package com.rakire.auth;

import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;

import java.util.regex.Pattern;

/** Normalise un numéro au format E.164 (+22670000000). */
public final class PhoneNumbers {

    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    private PhoneNumbers() {
    }

    public static String normalize(String raw) {
        if (raw == null) {
            throw invalid();
        }
        String phone = raw.replaceAll("[\\s.\\-()]", "");
        if (phone.startsWith("00")) {
            phone = "+" + phone.substring(2);
        }
        if (!E164.matcher(phone).matches()) {
            throw invalid();
        }
        return phone;
    }

    /**
     * Masque un numéro pour les journaux : {@code +22670123456} devient {@code +22670****56}.
     *
     * <p>Un numéro de téléphone est une donnée personnelle et le seul identifiant de compte
     * de la plateforme : il n'a pas à être écrit en clair dans des journaux qui seront
     * agrégés, conservés et lus par des tiers. On en garde juste assez pour rapprocher
     * plusieurs lignes lors d'une investigation.
     */
    public static String mask(String phone) {
        if (phone == null || phone.isBlank()) {
            return "(absent)";
        }
        if (phone.length() <= 8) {
            return "*".repeat(phone.length());
        }
        String debut = phone.substring(0, 6);
        String fin = phone.substring(phone.length() - 2);
        return debut + "*".repeat(phone.length() - 8) + fin;
    }

    private static ApiException invalid() {
        return new ApiException(ErrorCode.INVALID_PHONE,
                "Numéro invalide : utilisez le format international, ex. +22670000000");
    }
}
