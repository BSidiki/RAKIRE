package com.rakire.ratelimit;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Clés de limitation dérivées d'une adresse IP.
 *
 * <p>Limiter uniquement par adresse exacte serait sans effet en IPv6 : un abonné dispose
 * couramment d'un /64 entier, soit des milliards d'adresses, et il lui suffirait d'en
 * changer à chaque requête. On limite donc aussi par réseau :
 * <ul>
 *   <li>IPv6 → agrégation sur le <strong>/64</strong> (les 8 premiers octets) ;</li>
 *   <li>IPv4 → agrégation sur le <strong>/24</strong> (les 3 premiers octets).</li>
 * </ul>
 *
 * <p>Le quota par réseau est plus large que le quota par adresse : sur les réseaux mobiles
 * ouest-africains, de nombreux abonnés partagent une même adresse publique derrière le NAT
 * de l'opérateur.
 */
public final class IpKeys {

    /** Adresse absente ou non reconnue : les requêtes concernées partagent le même quota. */
    public static final String UNKNOWN = "inconnue";

    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

    private IpKeys() {
    }

    /** Clé de l'adresse exacte. */
    public static String address(String ip) {
        return isIpLiteral(ip) ? ip : UNKNOWN;
    }

    /** Clé du réseau : /24 en IPv4, /64 en IPv6. */
    public static String network(String ip) {
        if (!isIpLiteral(ip)) {
            return UNKNOWN;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            byte[] bytes = address.getAddress();
            if (address instanceof Inet4Address) {
                return "v4/" + (bytes[0] & 0xFF) + "." + (bytes[1] & 0xFF) + "." + (bytes[2] & 0xFF) + ".0/24";
            }
            if (address instanceof Inet6Address) {
                return "v6/" + HexFormat.of().formatHex(Arrays.copyOf(bytes, 8)) + "::/64";
            }
            return UNKNOWN;
        } catch (UnknownHostException e) {
            return UNKNOWN;
        }
    }

    /**
     * N'accepte qu'une adresse littérale.
     *
     * <p><strong>Important</strong> : {@code InetAddress.getByName} résout les noms de
     * domaine. Comme une partie de ces valeurs provient d'en-têtes contrôlés par le client
     * (X-Forwarded-For), laisser passer un nom offrirait une requête DNS par appel, donc un
     * moyen de faire travailler le serveur — voire de sonder un réseau interne.
     *
     * <p>Une chaîne contenant « : » ne peut pas être un nom d'hôte : elle est traitée comme
     * une adresse IPv6. Sinon, seul le format IPv4 pointé est accepté.
     * ({@code InetAddress.ofLiteral} ferait ce travail, mais n'existe qu'à partir de Java 22.)
     */
    private static boolean isIpLiteral(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        return value.indexOf(':') >= 0 || IPV4.matcher(value).matches();
    }
}
