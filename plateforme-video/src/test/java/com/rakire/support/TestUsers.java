package com.rakire.support;

import com.rakire.domain.enums.UserRole;
import com.rakire.domain.user.User;
import com.rakire.repository.UserRepository;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicLong;

/** Création d'utilisateurs de test. */
public final class TestUsers {

    /** Garantit des numéros et des pseudos uniques : les deux colonnes sont UNIQUE en base. */
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private TestUsers() {
    }

    /** Utilisateur actif, majeur, rattaché au Burkina Faso. */
    public static User active(UserRepository users) {
        long n = SEQUENCE.incrementAndGet();
        User user = new User();
        user.setPhone(String.format("+22670%06d", n));
        user.setUsername(String.format("testeur%06d", n));
        user.setDisplayName("Testeur " + n);
        user.setBirthDate(LocalDate.now().minusYears(20));
        user.setCountryCode("BF");
        return users.save(user);
    }

    /**
     * Modérateur actif. Le rôle est relu en base à chaque décision (règle 4.4) : un compte
     * ordinaire présenté comme modérateur serait refusé.
     */
    public static User moderator(UserRepository users) {
        User user = active(users);
        user.setRole(UserRole.MODERATOR);
        return users.save(user);
    }
}
