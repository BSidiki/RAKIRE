package com.rakire.push;

import java.util.Map;

/**
 * Ce qu'un appareil reçoit.
 *
 * @param titre   ligne de titre affichée par le système
 * @param corps   texte de la notification, déjà rédigé dans la langue du destinataire
 * @param donnees informations d'aiguillage — type, cible — pour que l'application ouvre
 *                le bon écran. Uniquement des identifiants : une charge utile de push
 *                traverse les serveurs de Google et n'a pas à transporter de contenu.
 */
public record PushMessage(String titre, String corps, Map<String, String> donnees) {
}
