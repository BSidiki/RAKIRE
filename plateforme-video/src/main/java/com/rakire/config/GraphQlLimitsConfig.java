package com.rakire.config;

import graphql.analysis.FieldComplexityCalculator;
import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bornes de profondeur et de complexité des requêtes GraphQL (R5).
 *
 * <p>Le schéma contient des boucles — un compte a des vidéos, qui ont un auteur, qui a des
 * vidéos… Sans borne, quelques lignes de requête suffisent à faire lire des millions de
 * lignes à la base : une attaque à la portée de n'importe qui, puisque {@code /graphql} est
 * ouvert (certaines lectures sont publiques).
 *
 * <p>La <strong>profondeur</strong> seule ne suffit pas : trois niveaux de
 * {@code videos(first: 50)} imbriqués restent peu profonds et coûtent 50 × 50 × 50 lignes.
 * La complexité est donc <strong>pondérée par la taille des listes</strong> : chaque champ
 * qui porte un argument {@code first} compte autant de fois qu'il demande d'éléments. La
 * complexité standard de graphql-java, qui compte les champs sans regarder les listes,
 * laisserait passer exactement ce cas.
 *
 * <p>Les valeurs par défaut laissent une marge large aux requêtes de l'application : la
 * plus profonde reste sous 12 niveaux, la plus lourde (une page de vingt duels) pèse
 * environ 2 300.
 */
@Configuration
@EnableConfigurationProperties(GraphQlLimitsConfig.Limites.class)
public class GraphQlLimitsConfig {

    /**
     * @param maxDepth      profondeur maximale d'une requête
     * @param maxComplexity complexité maximale, pondérée par la taille des listes
     */
    @ConfigurationProperties(prefix = "app.graphql")
    public record Limites(Integer maxDepth, Integer maxComplexity) {
        public Limites {
            if (maxDepth == null || maxDepth <= 0) maxDepth = 15;
            if (maxComplexity == null || maxComplexity <= 0) maxComplexity = 5000;
        }
    }

    /** Plafond de `first` côté serveur (règle GraphQL du projet) : au-delà, on compte 50. */
    static final int PAGE_MAX = 50;

    @Bean
    MaxQueryDepthInstrumentation profondeurMaximale(Limites limites) {
        return new MaxQueryDepthInstrumentation(limites.maxDepth());
    }

    @Bean
    MaxQueryComplexityInstrumentation complexiteMaximale(Limites limites) {
        return new MaxQueryComplexityInstrumentation(limites.maxComplexity(), parTailleDeListe());
    }

    /**
     * Un champ coûte 1 plus ce que coûtent ses enfants, le tout multiplié par le nombre
     * d'éléments demandés quand il porte un argument {@code first}.
     */
    static FieldComplexityCalculator parTailleDeListe() {
        return (environnement, complexiteDesEnfants) -> {
            Object first = environnement.getArguments().get("first");
            int elements = first instanceof Number n && n.intValue() > 0
                    ? Math.min(n.intValue(), PAGE_MAX)
                    : 1;
            return (1 + complexiteDesEnfants) * elements;
        };
    }
}
