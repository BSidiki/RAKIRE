package com.rakire.graphql;

import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import graphql.schema.DataFetcher;
import graphql.schema.FieldCoordinates;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLSchema;
import graphql.schema.GraphQLType;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.metamodel.EntityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.execution.GraphQlSource;
import org.springframework.graphql.execution.SelfDescribingDataFetcher;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Aucune relation paresseuse ne doit être lue par le résolveur par défaut de GraphQL.
 *
 * <p>{@code open-in-view} est désactivé (règle 4.2) : le résolveur par défaut lit le champ
 * de l'entité après la fermeture de la transaction, et un proxy paresseux y échoue sur
 * {@code LazyInitializationException}. Le défaut a frappé trois fois — auteur des vidéos,
 * auteur des commentaires, son des vidéos — sans qu'aucun test le voie, parce que les tests
 * de service lisent les entités à l'intérieur de la transaction.
 *
 * <p>Ce test ne suppose rien : il démarre l'application, puis confronte le schéma GraphQL
 * réellement construit au métamodèle JPA. Toute relation {@code @ManyToOne} ou
 * {@code @OneToOne} paresseuse exposée dans le schéma doit être <strong>rechargée</strong> :
 * par un {@code @BatchMapping}, ou par un {@code @SchemaMapping} qui passe par un
 * {@code DataLoader} (il rend alors un {@code CompletableFuture}).
 *
 * <p>Un simple {@code @SchemaMapping} ne suffit pas : {@code return video.getAuthor()}
 * renvoie le proxy tel quel, et suppose que la requête d'origine l'a chargé. Vrai dans les
 * fils, faux pour la vidéo que rend {@code likeVideo} — c'est ce qui a cassé le « j'aime ».
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class LazyRelationsRuleTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    GraphQlSource graphQlSource;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    /**
     * Relations exposées sous un autre nom que celui de l'entité. Exposer une relation
     * renommée impose de l'ajouter ici, sans quoi ce test ne la verrait pas.
     */
    private static final Map<String, String> RENOMMEES = Map.of(
            "Comment.author", "user");

    @Test
    @DisplayName("Toute relation paresseuse exposée par GraphQL a son propre résolveur")
    void aucuneRelationParesseuseAuResolveurParDefaut() {
        GraphQLSchema schema = graphQlSource.schema();
        List<String> fautes = new ArrayList<>();
        int verifiees = 0;

        for (EntityType<?> entite : entityManagerFactory.getMetamodel().getEntities()) {
            Class<?> classe = entite.getJavaType();
            GraphQLType type = schema.getType(classe.getSimpleName());
            if (!(type instanceof GraphQLObjectType objet)) {
                continue;
            }
            for (Field champ : champs(classe)) {
                if (!estParesseux(champ)) {
                    continue;
                }
                GraphQLFieldDefinition definition = objet.getFieldDefinition(champ.getName());
                if (definition == null) {
                    definition = renommee(objet, champ.getName());
                }
                if (definition == null) {
                    continue;
                }
                verifiees++;
                DataFetcher<?> resolveur = schema.getCodeRegistry().getDataFetcher(
                        FieldCoordinates.coordinates(objet, definition), definition);
                if (!recharge(resolveur)) {
                    fautes.add(objet.getName() + "." + definition.getName()
                            + " (" + deballer(resolveur).getClass().getSimpleName() + ")");
                }
            }
        }

        assertThat(verifiees)
                .as("le test doit trouver des relations à vérifier, sinon il ne prouve rien")
                .isGreaterThan(0);
        assertThat(fautes)
                .as("relations paresseuses non rechargees : servez-les par un @BatchMapping "
                        + "dans RelationBatchController")
                .isEmpty();
    }

    private static boolean estParesseux(Field champ) {
        ManyToOne plusieurs = champ.getAnnotation(ManyToOne.class);
        if (plusieurs != null) {
            return plusieurs.fetch() == FetchType.LAZY;
        }
        OneToOne un = champ.getAnnotation(OneToOne.class);
        return un != null && un.fetch() == FetchType.LAZY;
    }

    private static GraphQLFieldDefinition renommee(GraphQLObjectType objet, String champJava) {
        for (var entree : RENOMMEES.entrySet()) {
            String[] coordonnees = entree.getKey().split("[.]");
            if (coordonnees[0].equals(objet.getName()) && entree.getValue().equals(champJava)) {
                return objet.getFieldDefinition(coordonnees[1]);
            }
        }
        return null;
    }

    /**
     * Vrai si le résolveur recharge la relation au lieu de renvoyer le proxy.
     *
     * <p>Deux formes admises : un {@code @BatchMapping}, ou un résolveur qui passe par un
     * {@code DataLoader} et rend donc un {@code CompletableFuture}. Un résolveur qui rend
     * directement l'entité ne peut que renvoyer le proxy. Spring enveloppe chaque résolveur
     * dans un décorateur ; on remonte jusqu'au vrai.
     */
    private static boolean recharge(DataFetcher<?> resolveur) {
        Object reel = deballer(resolveur);
        if (reel.getClass().getSimpleName().equals("BatchMappingDataFetcher")) {
            return true;
        }
        if (reel instanceof SelfDescribingDataFetcher<?> decrit) {
            Class<?> retour = decrit.getReturnType().resolve();
            return retour != null && CompletableFuture.class.isAssignableFrom(retour);
        }
        return false;
    }

    private static Object deballer(DataFetcher<?> resolveur) {
        Object courant = resolveur;
        while (courant.getClass().getName().startsWith(
                "org.springframework.graphql.execution.ContextDataFetcherDecorator")) {
            courant = champDelegue(courant);
        }
        return courant;
    }

    private static Object champDelegue(Object decorateur) {
        for (Class<?> c = decorateur.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field delegue = c.getDeclaredField("delegate");
                delegue.setAccessible(true);
                return delegue.get(decorateur);
            } catch (NoSuchFieldException e) {
                // On remonte d'un cran.
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("Décorateur sans délégué : " + decorateur.getClass());
    }

    private static List<Field> champs(Class<?> classe) {
        List<Field> champs = new ArrayList<>();
        for (Class<?> c = classe; c != null && c != Object.class; c = c.getSuperclass()) {
            champs.addAll(List.of(c.getDeclaredFields()));
        }
        return champs;
    }
}
