package com.rakire.config;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.IntValue;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.Coercing;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import graphql.schema.GraphQLScalarType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Scalaires personnalisés du schéma : DateTime (Instant), Date (LocalDate), Long. */
@Configuration
public class GraphQlScalarConfig {

    @Bean
    RuntimeWiringConfigurer customScalars() {
        return wiring -> wiring
                .scalar(dateTimeScalar())
                .scalar(dateScalar())
                .scalar(longScalar());
    }

    static GraphQLScalarType dateTimeScalar() {
        return GraphQLScalarType.newScalar()
                .name("DateTime")
                .description("Date et heure ISO-8601 en UTC")
                .coercing(new Coercing<Instant, String>() {
                    @Override
                    public String serialize(Object value, GraphQLContext ctx, Locale locale) {
                        if (value instanceof Instant i) return i.toString();
                        if (value instanceof OffsetDateTime o) return o.toInstant().toString();
                        throw new CoercingSerializeException("DateTime attendu, reçu : " + value);
                    }

                    @Override
                    public Instant parseValue(Object input, GraphQLContext ctx, Locale locale) {
                        try {
                            return Instant.parse(input.toString());
                        } catch (DateTimeParseException e) {
                            throw new CoercingParseValueException("DateTime invalide : " + input);
                        }
                    }

                    @Override
                    public Instant parseLiteral(Value<?> input, CoercedVariables vars, GraphQLContext ctx, Locale locale) {
                        if (input instanceof StringValue s) {
                            try {
                                return Instant.parse(s.getValue());
                            } catch (DateTimeParseException e) {
                                throw new CoercingParseLiteralException("DateTime invalide : " + s.getValue());
                            }
                        }
                        throw new CoercingParseLiteralException("Chaîne ISO-8601 attendue pour DateTime");
                    }

                    @Override
                    public Value<?> valueToLiteral(Object input, GraphQLContext ctx, Locale locale) {
                        return StringValue.of(serialize(input, ctx, locale));
                    }
                })
                .build();
    }

    static GraphQLScalarType dateScalar() {
        return GraphQLScalarType.newScalar()
                .name("Date")
                .description("Date ISO-8601")
                .coercing(new Coercing<LocalDate, String>() {
                    @Override
                    public String serialize(Object value, GraphQLContext ctx, Locale locale) {
                        if (value instanceof LocalDate d) return d.toString();
                        throw new CoercingSerializeException("Date attendue, reçu : " + value);
                    }

                    @Override
                    public LocalDate parseValue(Object input, GraphQLContext ctx, Locale locale) {
                        try {
                            return LocalDate.parse(input.toString());
                        } catch (DateTimeParseException e) {
                            throw new CoercingParseValueException("Date invalide : " + input);
                        }
                    }

                    @Override
                    public LocalDate parseLiteral(Value<?> input, CoercedVariables vars, GraphQLContext ctx, Locale locale) {
                        if (input instanceof StringValue s) {
                            try {
                                return LocalDate.parse(s.getValue());
                            } catch (DateTimeParseException e) {
                                throw new CoercingParseLiteralException("Date invalide : " + s.getValue());
                            }
                        }
                        throw new CoercingParseLiteralException("Chaîne ISO-8601 attendue pour Date");
                    }

                    @Override
                    public Value<?> valueToLiteral(Object input, GraphQLContext ctx, Locale locale) {
                        return StringValue.of(serialize(input, ctx, locale));
                    }
                })
                .build();
    }

    static GraphQLScalarType longScalar() {
        return GraphQLScalarType.newScalar()
                .name("Long")
                .description("Entier 64 bits")
                .coercing(new Coercing<Long, Long>() {
                    @Override
                    public Long serialize(Object value, GraphQLContext ctx, Locale locale) {
                        if (value instanceof Number n) return n.longValue();
                        throw new CoercingSerializeException("Long attendu, reçu : " + value);
                    }

                    @Override
                    public Long parseValue(Object input, GraphQLContext ctx, Locale locale) {
                        if (input instanceof Number n) return n.longValue();
                        try {
                            return Long.parseLong(input.toString());
                        } catch (NumberFormatException e) {
                            throw new CoercingParseValueException("Long invalide : " + input);
                        }
                    }

                    @Override
                    public Long parseLiteral(Value<?> input, CoercedVariables vars, GraphQLContext ctx, Locale locale) {
                        try {
                            if (input instanceof IntValue i) return i.getValue().longValueExact();
                            if (input instanceof StringValue s) return Long.parseLong(s.getValue());
                        } catch (ArithmeticException | NumberFormatException e) {
                            throw new CoercingParseLiteralException("Valeur hors limites pour Long");
                        }
                        throw new CoercingParseLiteralException("Entier attendu pour Long");
                    }

                    @Override
                    public Value<?> valueToLiteral(Object input, GraphQLContext ctx, Locale locale) {
                        return new IntValue(BigInteger.valueOf(serialize(input, ctx, locale)));
                    }
                })
                .build();
    }
}
