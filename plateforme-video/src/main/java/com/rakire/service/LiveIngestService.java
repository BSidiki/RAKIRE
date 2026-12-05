package com.rakire.service;

import com.rakire.domain.enums.LiveStatus;
import com.rakire.domain.enums.UserStatus;
import com.rakire.domain.live.LiveStream;
import com.rakire.repository.LiveStreamRepository;
import com.rakire.security.Hashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le dialogue avec le serveur de diffusion (MediaMTX) : qui peut publier, et quand le
 * flux d'un direct commence ou s'interrompt (R33).
 *
 * <p>Un direct a pour chemin {@code live/{id}}. Le chemin est public — c'est lui qu'on
 * lit —, la clé de diffusion ne l'est pas : elle arrive à part, en paramètre {@code key},
 * et seul son condensat est comparé, en temps constant.
 */
@Service
public class LiveIngestService {

    private static final Logger log = LoggerFactory.getLogger(LiveIngestService.class);

    private static final Pattern CHEMIN = Pattern.compile("^live/([0-9a-fA-F-]{36})$");
    private static final Pattern CLE = Pattern.compile("(?:^|&)key=([^&]+)");

    private final LiveStreamRepository lives;
    private final LiveService liveService;
    private final Clock clock;

    public LiveIngestService(LiveStreamRepository lives, LiveService liveService, Clock clock) {
        this.lives = lives;
        this.liveService = liveService;
        this.clock = clock;
    }

    /**
     * Peut-on publier sur ce chemin avec cette requête ?
     *
     * <p>Oui seulement si le direct existe, n'est pas terminé, que son hôte est toujours
     * actif — un compte suspendu pendant la préparation ne diffuse pas — et que la clé
     * correspond.
     */
    @Transactional(readOnly = true)
    public boolean peutPublier(String chemin, String requete) {
        Optional<LiveStream> live = direct(chemin);
        String cle = cle(requete);
        if (live.isEmpty() || cle == null) {
            return false;
        }
        LiveStream l = live.get();
        boolean ouvert = l.getStatus() == LiveStatus.LIVE || l.getStatus() == LiveStatus.SCHEDULED;
        boolean hoteActif = l.getHost().getStatus() == UserStatus.ACTIVE;
        boolean bonneCle = Hashing.constantTimeEquals(l.getStreamKeyHash(), Hashing.sha256Hex(cle));
        return ouvert && hoteActif && bonneCle;
    }

    /**
     * Le flux est arrivé : le direct devient lisible. Un direct programmé commence ici, et
     * un signal revenu dans le délai de grâce reprend sans rien perdre.
     */
    @Transactional
    public void signalRecu(String chemin) {
        direct(chemin).ifPresent(live -> {
            if (live.getStatus() == LiveStatus.SCHEDULED) {
                live.setStatus(LiveStatus.LIVE);
                live.setStartedAt(Instant.now(clock));
            }
            if (live.getStatus() != LiveStatus.LIVE) {
                return;   // terminé entre-temps : on n'y revient pas
            }
            live.setPlaybackKey(chemin);
            live.setSignalLostAt(null);
        });
    }

    /**
     * Le flux s'est interrompu. Le direct n'est pas terminé pour autant : l'hôte a un
     * délai de grâce pour revenir, voir {@link LiveSignalSteps}.
     */
    @Transactional
    public void signalPerdu(String chemin) {
        direct(chemin)
                .filter(live -> live.getStatus() == LiveStatus.LIVE)
                .ifPresent(live -> live.setSignalLostAt(Instant.now(clock)));
    }

    /** Termine un direct au nom du serveur, et prévient ses spectateurs. */
    @Transactional
    public boolean terminer(UUID liveId) {
        return lives.findById(liveId)
                .filter(live -> live.getStatus() == LiveStatus.LIVE)
                .map(live -> {
                    liveService.terminer(live.getHost().getId(), live.getId());
                    log.info("Direct {} terminé faute de signal", liveId);
                    return true;
                })
                .orElse(false);
    }

    private Optional<LiveStream> direct(String chemin) {
        if (chemin == null) {
            return Optional.empty();
        }
        Matcher m = CHEMIN.matcher(chemin);
        if (!m.matches()) {
            return Optional.empty();
        }
        try {
            return lives.findById(UUID.fromString(m.group(1)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String cle(String requete) {
        if (requete == null) {
            return null;
        }
        Matcher m = CLE.matcher(requete);
        return m.find() ? java.net.URLDecoder.decode(m.group(1), java.nio.charset.StandardCharsets.UTF_8) : null;
    }
}
