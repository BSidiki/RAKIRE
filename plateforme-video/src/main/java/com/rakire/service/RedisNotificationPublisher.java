package com.rakire.service;

import com.rakire.domain.notification.Notification;
import com.rakire.redis.RedisFeatures;
import com.rakire.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Diffusion des notifications à travers toutes les instances, par Redis Pub/Sub.
 *
 * <p>Sans cela, un utilisateur abonné sur l'instance A ne voit jamais une notification
 * publiée par l'instance B : derrière un répartiteur de charge, quelle instance porte
 * quelle connexion WebSocket est le fruit du hasard, donc la notification arrive ou
 * n'arrive pas selon les cas (R26).
 *
 * <p><strong>Le message ne transporte que l'identifiant et le destinataire.</strong>
 * Sérialiser la notification entière figerait le schéma JPA dans un format d'échange entre
 * instances : ajouter un champ obligerait alors à redéployer toutes les instances en même
 * temps, faute de quoi celles de l'ancienne version ne sauraient plus lire les messages des
 * nouvelles. L'instance qui a l'abonné recharge la ligne en base — une requête par
 * notification effectivement distribuée, et aucune sur les instances qui ne sont pas
 * concernées.
 *
 * <p>La distribution locale passe par {@link InMemoryNotificationPublisher} : publier, ici,
 * c'est écrire sur le canal, et rien d'autre. Redis renvoie le message à toutes les
 * instances, <strong>y compris celle qui l'a émis</strong>, si bien qu'il n'existe qu'un
 * seul chemin de distribution — celui qu'empruntent aussi les notifications venues
 * d'ailleurs, et donc le seul à devoir être correct.
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "app.redis", name = "enabled", havingValue = "true")
public class RedisNotificationPublisher implements NotificationPublisher, MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RedisNotificationPublisher.class);

    private static final String CANAL = "notifications";

    private final StringRedisTemplate redis;
    private final RedisFeatures features;
    private final NotificationRepository notifications;
    private final InMemoryNotificationPublisher local;
    private final String canal;

    public RedisNotificationPublisher(StringRedisTemplate redis, RedisFeatures features,
                                      NotificationRepository notifications,
                                      InMemoryNotificationPublisher local,
                                      RedisMessageListenerContainer ecoute) {
        this.redis = redis;
        this.features = features;
        this.notifications = notifications;
        this.local = local;
        this.canal = features.channel(CANAL);
        ecoute.addMessageListener(this, new ChannelTopic(this.canal));
    }

    @Override
    public void publish(Notification notification) {
        String message = notification.getId() + ":" + notification.getRecipientId();
        try {
            redis.convertAndSend(canal, message);
        } catch (RuntimeException e) {
            // Mieux vaut servir les abonnés de cette instance que personne du tout.
            log.warn("Diffusion Redis impossible, notification distribuée localement seulement : {}",
                    e.getMessage());
            local.publish(notification);
        }
    }

    @Override
    public Flux<Notification> forRecipient(UUID recipientId) {
        return local.forRecipient(recipientId);
    }

    /** Appelé par Redis, sur son propre fil d'exécution, pour chaque message du canal. */
    @Override
    public void onMessage(org.springframework.data.redis.connection.Message message, byte[] motif) {
        String contenu = new String(message.getBody(), StandardCharsets.UTF_8);
        int separateur = contenu.indexOf(':');
        if (separateur <= 0) {
            log.warn("Message de notification illisible, ignoré");
            return;
        }
        try {
            UUID destinataire = UUID.fromString(contenu.substring(separateur + 1));
            if (!local.aUnAbonne(destinataire)) {
                return;   // personne ici : inutile d'interroger la base
            }
            long id = Long.parseLong(contenu.substring(0, separateur));
            notifications.findById(id).ifPresent(local::publish);
        } catch (RuntimeException e) {
            // Un message malformé ou une base momentanément indisponible ne doit pas
            // interrompre l'écoute : le conteneur ne réabonnerait pas ce canal.
            log.warn("Notification non distribuée : {}", e.getMessage());
        }
    }
}
