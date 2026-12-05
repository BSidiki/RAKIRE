package com.rakire.service;

import com.rakire.domain.notification.Notification;
import com.rakire.redis.RedisFeatures;
import com.rakire.repository.NotificationRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La traversée des instances.
 *
 * <p>Deux jeux de composants, comme deux serveurs derrière un répartiteur de charge, reliés
 * par un seul Redis. C'est précisément ce qu'aucune doublure ne saurait montrer, et c'est
 * la seule raison d'être de cette implémentation.
 */
class RedisNotificationPublisherTest {

    private static final Duration DELAI = Duration.ofSeconds(5);

    private static GenericContainer<?> redis;
    private static final List<LettuceConnectionFactory> fabriques = new CopyOnWriteArrayList<>();
    private static final List<RedisMessageListenerContainer> ecoutes = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void demarrer() {
        redis = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine")).withExposedPorts(6379);
        redis.start();
    }

    @AfterAll
    static void arreter() {
        ecoutes.forEach(RedisMessageListenerContainer::stop);
        fabriques.forEach(LettuceConnectionFactory::destroy);
        if (redis != null) {
            redis.stop();
        }
    }

    /** Un « serveur » : ses propres connexions, son propre flux local. */
    private record Instance(RedisNotificationPublisher publisher, InMemoryNotificationPublisher local) {}

    @Test
    @DisplayName("Une notification publiée sur une instance atteint un abonné de l'autre")
    void traverseLesInstances() {
        UUID destinataire = UUID.randomUUID();
        Notification notification = notification(1L, destinataire);
        NotificationRepository depot = depotRendant(notification);

        Instance emettrice = instance(depot);
        Instance abonnee = instance(depot);

        StepVerifier.create(abonnee.publisher().forRecipient(destinataire).next())
                .then(() -> publierUneFoisAbonne(abonnee.local(), destinataire,
                        emettrice.publisher(), notification))
                .expectNextMatches(recue -> destinataire.equals(recue.getRecipientId()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Une instance sans abonné concerné n'interroge pas la base")
    void nInterrogePasLaBaseSansAbonne() throws InterruptedException {
        // Sinon chaque instance ferait une requête pour chaque notification de la
        // plateforme, alors qu'une seule d'entre elles est concernée.
        NotificationRepository depot = mock(NotificationRepository.class);
        Instance seule = instance(depot);

        seule.publisher().publish(notification(2L, UUID.randomUUID()));
        Thread.sleep(500);   // laisser au message le temps de revenir de Redis

        verify(depot, never()).findById(anyLong());
    }

    @Test
    @DisplayName("Redis injoignable : la notification est au moins servie localement")
    void secoursLocal() {
        // Perdre la notification pour tout le monde serait pire que la servir aux seuls
        // abonnés de cette instance.
        UUID destinataire = UUID.randomUUID();
        Notification notification = notification(3L, destinataire);

        LettuceConnectionFactory morte = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", 6399));
        morte.afterPropertiesSet();
        StringRedisTemplate injoignable = new StringRedisTemplate(morte);
        injoignable.afterPropertiesSet();

        InMemoryNotificationPublisher local = new InMemoryNotificationPublisher();
        RedisNotificationPublisher publisher = new RedisNotificationPublisher(
                injoignable, new RedisFeatures(true, "test"), mock(NotificationRepository.class),
                local, new RedisMessageListenerContainer());

        StepVerifier.create(publisher.forRecipient(destinataire).next())
                .then(() -> publierUneFoisAbonne(local, destinataire, publisher, notification))
                .expectNextCount(1)
                .verifyComplete();

        morte.destroy();
    }

    private static Instance instance(NotificationRepository depot) {
        LettuceConnectionFactory fabrique = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(redis.getHost(), redis.getMappedPort(6379)));
        fabrique.afterPropertiesSet();
        fabriques.add(fabrique);

        RedisMessageListenerContainer ecoute = new RedisMessageListenerContainer();
        ecoute.setConnectionFactory(fabrique);
        ecoute.afterPropertiesSet();
        ecoute.start();
        ecoutes.add(ecoute);

        StringRedisTemplate template = new StringRedisTemplate(fabrique);
        template.afterPropertiesSet();

        InMemoryNotificationPublisher local = new InMemoryNotificationPublisher();
        return new Instance(new RedisNotificationPublisher(
                template, new RedisFeatures(true, "test"), depot, local, ecoute), local);
    }

    /**
     * L'abonnement Reactor s'établit sur un autre fil que celui du test : publier trop tôt
     * enverrait le message avant que le flux n'écoute, et le test échouerait au hasard.
     */
    private static void publierUneFoisAbonne(InMemoryNotificationPublisher local, UUID destinataire,
                                             NotificationPublisher emetteur, Notification notification) {
        long limite = System.nanoTime() + DELAI.toNanos();
        while (!local.aUnAbonne(destinataire) && System.nanoTime() < limite) {
            Thread.onSpinWait();
        }
        emetteur.publish(notification);
    }

    private static NotificationRepository depotRendant(Notification notification) {
        NotificationRepository depot = mock(NotificationRepository.class);
        when(depot.findById(notification.getId())).thenReturn(Optional.of(notification));
        return depot;
    }

    private static Notification notification(long id, UUID destinataire) {
        Notification n = new Notification();
        n.setId(id);
        n.setRecipientId(destinataire);
        return n;
    }
}
