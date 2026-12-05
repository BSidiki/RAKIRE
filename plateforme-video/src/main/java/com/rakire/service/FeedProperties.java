package com.rakire.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Réglages du fil « Pour toi ».
 *
 * @param headSize        nombre de vidéos lues dans l'index avant reclassement. Le bonus
 *                        « même ville » dépend du spectateur : il ne peut donc pas entrer
 *                        dans un score indexé, et s'applique en mémoire sur cette tête de
 *                        liste. Plus elle est large, plus une vidéo locale peu classée au
 *                        niveau global a de chances de remonter — et plus chaque page coûte.
 * @param window          ancienneté maximale des vidéos du fil
 * @param rescoreInterval délai entre deux recalculs du score
 * @param cityBonus       multiplicateur appliqué aux vidéos de la ville du spectateur
 * @param freshnessBonus  points accordés à une vidéo du seul fait d'être publiée, sans
 *                        quoi une vidéo neuve, compteurs à zéro, obtient un score nul
 *                        et n'entre jamais dans le fil (R27). Exprimé dans l'unité de
 *                        l'engagement : 10 vaut un peu plus de trois likes.
 * @param seenRetention   durée pendant laquelle une vidéo vue reste écartée du fil
 * @param maxSeen         nombre de vidéos vues retenues par spectateur, les plus récentes.
 *                        Borne la mémoire : sans lui, un gros consommateur accumulerait
 *                        des dizaines de milliers d'identifiants pendant la rétention.
 */
@ConfigurationProperties(prefix = "app.feed")
public record FeedProperties(
        int headSize,
        Duration window,
        Duration rescoreInterval,
        double cityBonus,
        double freshnessBonus,
        Duration seenRetention,
        int maxSeen
) {

    public FeedProperties {
        if (headSize <= 0) {
            throw new IllegalStateException("app.feed.head-size doit être positif");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalStateException("app.feed.window est obligatoire et doit être positive");
        }
        if (rescoreInterval == null || rescoreInterval.isZero() || rescoreInterval.isNegative()) {
            throw new IllegalStateException("app.feed.rescore-interval est obligatoire et doit être positif");
        }
        if (cityBonus < 1) {
            throw new IllegalStateException("app.feed.city-bonus doit être supérieur ou égal à 1");
        }
        if (freshnessBonus < 0) {
            throw new IllegalStateException("app.feed.freshness-bonus ne peut pas être négatif");
        }
        if (seenRetention == null || seenRetention.isNegative()) {
            throw new IllegalStateException("app.feed.seen-retention est obligatoire");
        }
        if (maxSeen <= 0) {
            throw new IllegalStateException("app.feed.max-seen doit être positif");
        }
    }
}
