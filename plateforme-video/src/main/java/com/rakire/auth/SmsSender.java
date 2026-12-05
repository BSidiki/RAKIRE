package com.rakire.auth;

/** Envoi de SMS ; une implémentation par fournisseur (opérateur local, agrégateur...). */
public interface SmsSender {

    void send(String phoneE164, String message);
}
