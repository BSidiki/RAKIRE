package com.rakire.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * Détermine l'adresse du client réel.
 *
 * <p><strong>{@code X-Forwarded-For} n'est cru que si la requête provient d'un proxy de
 * confiance</strong> déclaré dans {@code app.rate-limit.trusted-proxies}. Cet en-tête est
 * posé par le client : le croire sans condition permettrait d'annoncer une adresse
 * différente à chaque requête, ce qui viderait la limitation de son sens. Par défaut la
 * liste est vide, donc seule l'adresse de la connexion est utilisée.
 *
 * <p>Quand la chaîne est digne de confiance, on la parcourt <em>de droite à gauche</em> et
 * on retient la première adresse qui n'est pas un proxy connu : les entrées de gauche sont
 * ajoutées par le client et peuvent être inventées, seules celles ajoutées par nos propres
 * proxys sont fiables.
 */
@Component
public class ClientIpResolver {

    private static final Logger log = LoggerFactory.getLogger(ClientIpResolver.class);

    /** HttpHeaders ne déclare pas cette constante. */
    private static final String X_FORWARDED_FOR = "X-Forwarded-For";

    private final List<IpAddressMatcher> trustedProxies;

    public ClientIpResolver(RateLimitProperties properties) {
        this.trustedProxies = properties.trustedProxies().stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(ClientIpResolver::matcher)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** @return l'adresse du client, ou null si elle est indéterminable. */
    public String resolve(InetSocketAddress remoteAddress, HttpHeaders headers) {
        String direct = direct(remoteAddress);
        if (direct == null || !isTrustedProxy(direct)) {
            return direct;
        }
        String forwarded = clientFromForwardedChain(headers);
        return forwarded != null ? forwarded : direct;
    }

    private static String direct(InetSocketAddress remoteAddress) {
        if (remoteAddress == null) {
            return null;
        }
        InetAddress address = remoteAddress.getAddress();
        if (address == null) {
            return null;
        }
        // getHostAddress() suffixe les adresses IPv6 locales de leur zone (%eth0).
        String value = address.getHostAddress();
        int zone = value.indexOf('%');
        return zone < 0 ? value : value.substring(0, zone);
    }

    private String clientFromForwardedChain(HttpHeaders headers) {
        List<String> values = headers.get(X_FORWARDED_FOR);
        if (values == null || values.isEmpty()) {
            return null;
        }
        List<String> chain = new ArrayList<>();
        for (String value : values) {
            for (String part : value.split(",")) {
                String candidate = normalize(part);
                if (candidate != null) {
                    chain.add(candidate);
                }
            }
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            if (!isTrustedProxy(chain.get(i))) {
                return chain.get(i);
            }
        }
        // Toute la chaîne est constituée de proxys connus : on prend l'entrée d'origine.
        return chain.isEmpty() ? null : chain.get(0);
    }

    /** Retire les crochets IPv6 et un éventuel port, puis ne garde qu'une adresse littérale. */
    private static String normalize(String raw) {
        String value = raw.trim();
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            value = end > 0 ? value.substring(1, end) : value.substring(1);
        } else if (value.indexOf('.') > 0 && value.indexOf(':') > 0) {
            value = value.substring(0, value.indexOf(':'));   // IPv4:port
        }
        return IpKeys.UNKNOWN.equals(IpKeys.address(value)) ? null : value;
    }

    private boolean isTrustedProxy(String ip) {
        for (IpAddressMatcher matcher : trustedProxies) {
            try {
                if (matcher.matches(ip)) {
                    return true;
                }
            } catch (IllegalArgumentException e) {
                // Adresse non comparable avec ce motif (IPv4 contre IPv6, par exemple).
            }
        }
        return false;
    }

    private static IpAddressMatcher matcher(String pattern) {
        try {
            return new IpAddressMatcher(pattern);
        } catch (IllegalArgumentException e) {
            log.error("Proxy de confiance ignoré, motif invalide : {}", pattern);
            return null;
        }
    }
}
