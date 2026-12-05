package com.rakire;

import com.rakire.storage.ObjectStorage;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.lang.reflect.Method;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exécute réellement chaque tâche planifiée.
 *
 * <p>Ce test existe à cause d'un défaut qui n'apparaissait qu'en production : une méthode
 * {@code @Transactional} appelée depuis sa propre classe ne passe pas par le proxy Spring,
 * son annotation reste sans effet, et la tâche meurt sur « No EntityManager with actual
 * transaction available ». Les tests unitaires ne le voyaient pas : ils appellent la méthode
 * de l'extérieur, donc <strong>à travers</strong> le proxy, précisément ce que le
 * planificateur fait et que l'auto-invocation ne fait pas.
 *
 * <p>Les tables sont vides ici, et c'est suffisant : l'absence de transaction est constatée
 * avant qu'une seule ligne soit touchée. Ce qu'on vérifie est le câblage, pas le résultat
 * métier — celui-ci a ses propres classes de test.
 *
 * <p>Les tâches sont découvertes dans le contexte, jamais énumérées à la main : une tâche
 * ajoutée demain est couverte sans que personne y pense.
 */
@SpringBootTest
@Import({PostgresTestcontainer.class, ScheduledJobsTest.SansStockageObjet.class})
class ScheduledJobsTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    /**
     * Aucun stockage objet ne tourne ici.
     *
     * <p>Le ménage des envois bruts interroge le stockage à chaque passage, même sans rien à
     * purger : sans cette doublure, la tâche échouerait sur un appel réseau, et le test
     * rapporterait une panne d'infrastructure comme un défaut du code.
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class SansStockageObjet {

        @Bean
        @Primary
        ObjectStorage stockageDeTest() {
            return new ObjectStorage() {
                @Override public PresignedUpload presignPut(String b, String k, String t,
                                                           long taille, Duration ttl) {
                    throw new UnsupportedOperationException("pas de stockage dans ce test");
                }
                @Override public URI presignGet(String b, String k, Duration ttl) {
                    throw new UnsupportedOperationException("pas de stockage dans ce test");
                }
                @Override public void copy(String bs, String ks, String bc, String kc) {
                    throw new UnsupportedOperationException("pas de stockage dans ce test");
                }
                @Override public void put(String b, String k, byte[] c, String t) {
                    throw new UnsupportedOperationException("pas de stockage dans ce test");
                }
                @Override public Optional<ObjectInfo> head(String b, String k) {
                    return Optional.empty();
                }
                @Override public byte[] readPrefix(String b, String k, int n) {
                    throw new UnsupportedOperationException("pas de stockage dans ce test");
                }
                @Override public void delete(String b, String k) {
                    throw new UnsupportedOperationException("pas de stockage dans ce test");
                }
                @Override public List<ObjectInfo> listOlderThan(String b, String p, Instant avant) {
                    return List.of();   // rien à purger
                }
            };
        }
    }

    @Autowired
    ApplicationContext contexte;

    @Test
    @DisplayName("Chaque tâche planifiée s'exécute sans erreur")
    void chaqueTachePlanifieeSExecute() {
        List<String> echecs = new ArrayList<>();

        for (Tache tache : tachesPlanifiees()) {
            try {
                tache.methode().invoke(tache.bean());
            } catch (Exception e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                echecs.add(tache.nom() + " → " + cause);
            }
        }

        assertThat(echecs)
                .as("une tâche qui échoue dès le premier passage ne tournera jamais")
                .isEmpty();
    }

    @Test
    @DisplayName("Toutes les tâches du contexte sont bien découvertes")
    void toutesLesTachesSontDecouvertes() {
        // Garde-fou du garde-fou : si la découverte cessait de trouver les tâches, le test
        // précédent passerait en n'exécutant rien du tout.
        assertThat(tachesPlanifiees()).extracting(Tache::nom)
                .hasSizeGreaterThanOrEqualTo(11)
                .anySatisfy(nom -> assertThat(nom).contains("RakireDuelJob"))
                .anySatisfy(nom -> assertThat(nom).contains("RankingJob"))
                .anySatisfy(nom -> assertThat(nom).contains("PaymentExpiryJob"));
    }

    // ------------------------------------------------------------------

    private record Tache(String nom, Object bean, Method methode) {}

    /**
     * Les méthodes {@code @Scheduled} du contexte, cherchées sur la classe cible mais
     * appelées sur le bean — c'est-à-dire à travers le proxy, exactement comme le fait le
     * planificateur de Spring.
     */
    private List<Tache> tachesPlanifiees() {
        List<Tache> taches = new ArrayList<>();
        for (Object bean : contexte.getBeansWithAnnotation(Component.class).values()) {
            Class<?> cible = AopUtils.getTargetClass(bean);
            for (Method methode : cible.getMethods()) {
                if (methode.getParameterCount() == 0
                        && AnnotatedElementUtils.hasAnnotation(methode, Scheduled.class)) {
                    taches.add(new Tache(cible.getSimpleName() + "." + methode.getName(),
                            bean, methode));
                }
            }
        }
        return taches;
    }
}
