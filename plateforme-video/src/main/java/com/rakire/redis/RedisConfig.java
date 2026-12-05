package com.rakire.redis;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Accès à Redis, présent uniquement quand {@code app.redis.enabled} est vrai.
 *
 * <p>Tout est échangé en texte : compteurs, identifiants, scores. Aucune sérialisation
 * d'objet Java, donc aucun couplage entre le format stocké et nos classes — un changement
 * d'entité ne peut pas rendre illisible ce qui est déjà en cache, et le contenu reste
 * inspectable avec {@code redis-cli} pendant un incident.
 */
@Configuration
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisConfig {

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory fabrique) {
        return new StringRedisTemplate(fabrique);
    }

    /**
     * Écoute des canaux Pub/Sub. Un seul conteneur pour toute l'application : il gère son
     * propre fil d'exécution et distribue aux abonnés inscrits.
     */
    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory fabrique) {
        RedisMessageListenerContainer conteneur = new RedisMessageListenerContainer();
        conteneur.setConnectionFactory(fabrique);
        return conteneur;
    }
}
