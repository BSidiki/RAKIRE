package com.rakire.service;

import com.rakire.domain.enums.RakireGroupType;
import com.rakire.domain.enums.UserRole;
import com.rakire.domain.rakire.RakireAlliance;
import com.rakire.domain.user.User;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
import com.rakire.support.PostgresTestcontainer;
import com.rakire.support.TestSecrets;
import com.rakire.support.TestUsers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Le comité décide avec les droits d'aujourd'hui, et retrouve ce qui attend validation.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class GovernanceSafeguardsTest {

    @DynamicPropertySource
    static void secrets(DynamicPropertyRegistry registry) {
        TestSecrets.register(registry);
    }

    @Autowired
    RakireGovernanceService gouvernance;

    @Autowired
    UserRepository users;

    @Test
    @DisplayName("Un modérateur rétrogradé ne saisit ni n'active plus d'alliance")
    void roleRetire() {
        User ancien = TestUsers.moderator(users);
        RakireAlliance a = creer(ancien);
        ancien.setRole(UserRole.USER);
        users.save(ancien);

        assertThatThrownBy(() -> gouvernance.activer(ancien.getId(), a.getId(), null))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> creer(ancien))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("Le catalogue du comité montre les alliances inactives, en attente d'abord")
    void catalogue() {
        User moderateur = TestUsers.moderator(users);
        RakireAlliance inactive = creer(moderateur);
        RakireAlliance active = creer(moderateur);
        gouvernance.activer(moderateur.getId(), active.getId(), null);

        var ids = gouvernance.catalogue().stream().map(RakireAlliance::getId).toList();
        assertThat(ids).contains(inactive.getId(), active.getId());
        assertThat(ids.indexOf(inactive.getId())).isLessThan(ids.indexOf(active.getId()));
    }

    private RakireAlliance creer(User moderateur) {
        return gouvernance.creerUneAlliance(moderateur.getId(),
                "Groupe " + UUID.randomUUID(), RakireGroupType.LOCALITE,
                "Groupe " + UUID.randomUUID(), RakireGroupType.LOCALITE,
                "BF", null, "Donnée de test", null);
    }
}
