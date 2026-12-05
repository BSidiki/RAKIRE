package com.rakire.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La confiance accordée à {@code X-Forwarded-For} est le point sensible de toute la
 * limitation : mal réglée, elle laisse n'importe qui annoncer une adresse différente à
 * chaque requête et rend les quotas décoratifs.
 */
class ClientIpResolverTest {

    private static final InetSocketAddress PROXY = new InetSocketAddress("10.0.0.5", 443);
    private static final InetSocketAddress DIRECT = new InetSocketAddress("41.203.10.7", 51000);

    @Test
    @DisplayName("Sans proxy de confiance, X-Forwarded-For est ignoré")
    void ignoreLEnTeteSansProxyDeConfiance() {
        ClientIpResolver resolver = resolver();   // aucune source de confiance

        String ip = resolver.resolve(DIRECT, headers("1.2.3.4"));

        assertThat(ip)
                .as("un client qui pose lui-même l'en-tête ne doit pas choisir son quota")
                .isEqualTo("41.203.10.7");
    }

    @Test
    @DisplayName("Derrière un proxy de confiance, l'adresse du client est retenue")
    void retientLAdresseDuClientDerriereUnProxy() {
        ClientIpResolver resolver = resolver("10.0.0.0/8");

        assertThat(resolver.resolve(PROXY, headers("41.203.10.7"))).isEqualTo("41.203.10.7");
    }

    @Test
    @DisplayName("Dans une chaîne, la dernière adresse non fiable l'emporte")
    void retientLaDerniereAdresseNonFiable() {
        // Le client peut inventer les entrées de gauche ; seules celles ajoutées par nos
        // propres proxys, à droite, sont dignes de foi.
        ClientIpResolver resolver = resolver("10.0.0.0/8");

        String ip = resolver.resolve(PROXY, headers("9.9.9.9, 41.203.10.7, 10.0.0.9"));

        assertThat(ip).isEqualTo("41.203.10.7");
    }

    @Test
    @DisplayName("Un en-tête absent laisse l'adresse de la connexion")
    void retombeSurLAdresseDeConnexion() {
        ClientIpResolver resolver = resolver("10.0.0.0/8");

        assertThat(resolver.resolve(PROXY, new HttpHeaders())).isEqualTo("10.0.0.5");
    }

    @Test
    @DisplayName("Les valeurs non exploitables de l'en-tête sont écartées")
    void ecarteLesValeursNonExploitables() {
        ClientIpResolver resolver = resolver("10.0.0.0/8");

        // Un nom de domaine ne doit jamais être retenu : il finirait résolu en DNS.
        assertThat(resolver.resolve(PROXY, headers("evil.example.com"))).isEqualTo("10.0.0.5");
    }

    @Test
    @DisplayName("Le port et les crochets IPv6 sont retirés")
    void normaliseLesFormes() {
        ClientIpResolver resolver = resolver("10.0.0.0/8");

        assertThat(resolver.resolve(PROXY, headers("41.203.10.7:51000"))).isEqualTo("41.203.10.7");
        assertThat(resolver.resolve(PROXY, headers("[2001:db8::1]:443"))).isEqualTo("2001:db8::1");
    }

    @Test
    @DisplayName("Une adresse indéterminable ne fait pas échouer la requête")
    void toleLAbsenceDAdresse() {
        assertThat(resolver().resolve(null, new HttpHeaders())).isNull();
    }

    private static HttpHeaders headers(String forwardedFor) {
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Forwarded-For", forwardedFor);
        return headers;
    }

    private static ClientIpResolver resolver(String... trustedProxies) {
        RateLimitProperties.Quota quota = new RateLimitProperties.Quota(10, Duration.ofHours(1));
        return new ClientIpResolver(new RateLimitProperties(
                true, List.of(trustedProxies), 1000, quota, quota, quota, quota, quota,
                new RateLimitProperties.SmsBudget(500, Duration.ofHours(1), 0.8)));
    }
}
