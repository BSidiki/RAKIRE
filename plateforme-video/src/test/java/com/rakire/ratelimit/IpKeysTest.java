package com.rakire.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IpKeysTest {

    @Test
    @DisplayName("Deux IPv6 du même /64 partagent leur quota de réseau")
    void regroupeLesIpv6DuMemeSlash64() {
        // Un abonné dispose couramment d'un /64 entier : sans ce regroupement, il lui
        // suffirait de changer d'adresse à chaque requête pour ignorer toute limite.
        String a = IpKeys.network("2001:db8:1234:5678:1111:2222:3333:4444");
        String b = IpKeys.network("2001:db8:1234:5678:9999:8888:7777:6666");

        assertThat(a).isEqualTo(b);
    }

    @Test
    @DisplayName("Deux IPv6 de /64 différents ne se gênent pas")
    void separeLesIpv6DeSlash64Differents() {
        assertThat(IpKeys.network("2001:db8:1234:5678::1"))
                .isNotEqualTo(IpKeys.network("2001:db8:1234:9999::1"));
    }

    @Test
    @DisplayName("Les IPv4 sont regroupées par /24")
    void regroupeLesIpv4ParSlash24() {
        assertThat(IpKeys.network("41.203.10.7")).isEqualTo(IpKeys.network("41.203.10.250"));
        assertThat(IpKeys.network("41.203.10.7")).isNotEqualTo(IpKeys.network("41.203.11.7"));
    }

    @Test
    @DisplayName("L'adresse exacte reste distincte de son réseau")
    void distingueAdresseEtReseau() {
        assertThat(IpKeys.address("41.203.10.7")).isNotEqualTo(IpKeys.network("41.203.10.7"));
        assertThat(IpKeys.address("41.203.10.7")).isEqualTo("41.203.10.7");
    }

    @Test
    @DisplayName("Un nom de domaine n'est jamais résolu")
    void refuseLesNomsDeDomaine() {
        // Essentiel : ces valeurs viennent d'en-têtes contrôlés par le client. Accepter un
        // nom déclencherait une requête DNS par appel, donc un moyen de faire travailler
        // le serveur, voire de sonder un réseau interne.
        assertThat(IpKeys.network("evil.example.com")).isEqualTo(IpKeys.UNKNOWN);
        assertThat(IpKeys.address("evil.example.com")).isEqualTo(IpKeys.UNKNOWN);
        assertThat(IpKeys.network("abc")).isEqualTo(IpKeys.UNKNOWN);
    }

    @Test
    @DisplayName("Une adresse absente ou vide donne une clé commune")
    void gereLAbsenceDAdresse() {
        assertThat(IpKeys.address(null)).isEqualTo(IpKeys.UNKNOWN);
        assertThat(IpKeys.network("  ")).isEqualTo(IpKeys.UNKNOWN);
    }
}
