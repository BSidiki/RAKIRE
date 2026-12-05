package com.rakire.graphql;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.asm.AnnotationVisitor;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.MethodVisitor;
import org.springframework.asm.SpringAsmInfo;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Règle d'architecture : <strong>toute méthode {@code @SubscriptionMapping} doit passer par
 * {@code SubscriptionAuthorizer}</strong>, y compris les abonnements publics, qui déclarent
 * leur intention avec {@code publicAccess()}.
 *
 * <p>Cette règle existe parce que {@code @PreAuthorize} est inopérant sur le transport
 * WebSocket (voir R12 dans docs/RISQUES.md) : rien, dans le compilateur ni dans Spring, ne
 * rattraperait un abonnement laissé sans contrôle d'accès. Ce test est le garde-fou.
 *
 * <p>Il lit le bytecode compilé plutôt que le code source : c'est le seul moyen de prouver
 * qu'un appel a bien lieu. L'ASM utilisé est celui embarqué dans spring-core, donc aucune
 * dépendance supplémentaire.
 *
 * <p>En cas d'échec, le correctif est d'ajouter l'appel manquant au début de la méthode —
 * pas d'assouplir ce test.
 */
class SubscriptionAuthorizationRuleTest {

    private static final String SUBSCRIPTION_MAPPING =
            "Lorg/springframework/graphql/data/method/annotation/SubscriptionMapping;";

    private static final String AUTHORIZER = "com/rakire/security/SubscriptionAuthorizer";

    @Test
    @DisplayName("Chaque @SubscriptionMapping appelle SubscriptionAuthorizer")
    void chaqueAbonnementPasseParLAutorisateur() throws IOException {
        Map<String, Boolean> subscriptions = scanSubscriptionMethods();

        assertThat(subscriptions)
                .as("aucun @SubscriptionMapping trouvé : le test passerait à vide, "
                        + "vérifier le scan des classes plutôt que de le supprimer")
                .isNotEmpty();

        List<String> sansControle = subscriptions.entrySet().stream()
                .filter(e -> !e.getValue())
                .map(Map.Entry::getKey)
                .toList();

        assertThat(sansControle)
                .as("ces abonnements n'appellent pas SubscriptionAuthorizer : ils sont ouverts "
                        + "à tous sans décision explicite. Ajouter requireUser(jwt), "
                        + "requireRole(jwt, ...) ou publicAccess() au début de la méthode.")
                .isEmpty();
    }

    /** Nom qualifié de chaque méthode d'abonnement -> appelle-t-elle l'autorisateur ? */
    private Map<String, Boolean> scanSubscriptionMethods() throws IOException {
        Map<String, Boolean> found = new LinkedHashMap<>();

        Resource[] classes = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:com/rakire/**/*.class");

        for (Resource resource : classes) {
            // Les classes de test ne portent pas de règle métier.
            if (resource.getURL().toString().contains("test-classes")) {
                continue;
            }
            try (InputStream in = resource.getInputStream()) {
                collectFrom(new ClassReader(in), found);
            }
        }
        return found;
    }

    private void collectFrom(ClassReader reader, Map<String, Boolean> found) {
        String className = reader.getClassName().replace('/', '.');

        reader.accept(new ClassVisitor(SpringAsmInfo.ASM_VERSION) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                return new MethodVisitor(SpringAsmInfo.ASM_VERSION) {

                    private boolean isSubscription;
                    private boolean callsAuthorizer;

                    @Override
                    public AnnotationVisitor visitAnnotation(String annotationDescriptor, boolean visible) {
                        if (SUBSCRIPTION_MAPPING.equals(annotationDescriptor)) {
                            isSubscription = true;
                        }
                        return null;
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String methodName,
                                                String methodDescriptor, boolean isInterface) {
                        if (AUTHORIZER.equals(owner)) {
                            callsAuthorizer = true;
                        }
                    }

                    @Override
                    public void visitEnd() {
                        if (isSubscription) {
                            found.put(className + "#" + name, callsAuthorizer);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES);
    }

    @Test
    @DisplayName("Le détecteur repère bien un abonnement sans contrôle d'accès")
    void leDetecteurSignaleUnAbonnementSansControle() throws IOException {
        // Sans cette vérification, un détecteur cassé qui répondrait toujours « conforme »
        // laisserait passer n'importe quoi tout en affichant un test vert.
        Map<String, Boolean> trouve = new LinkedHashMap<>();
        collectFrom(new ClassReader(AbonnementNonConforme.class.getName()), trouve);

        assertThat(trouve).hasSize(1);
        assertThat(trouve.values()).containsOnly(false);
    }

    /** Fixture volontairement non conforme : sert uniquement à éprouver le détecteur. */
    @SuppressWarnings("unused")
    static class AbonnementNonConforme {

        @SubscriptionMapping
        public Flux<String> exemple() {
            return Flux.empty();
        }
    }
}
