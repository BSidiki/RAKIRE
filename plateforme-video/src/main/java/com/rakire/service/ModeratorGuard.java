package com.rakire.service;

import com.rakire.domain.enums.UserRole;
import com.rakire.domain.enums.UserStatus;
import com.rakire.error.ApiException;
import com.rakire.error.ErrorCode;
import com.rakire.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Qu'un modérateur l'est encore, relu en base.
 *
 * <p>Règle 4.4 : un jeton reste valide jusqu'à quinze minutes après une suspension ou un
 * retrait du rôle. {@code @PreAuthorize} ne lit que le jeton ; toute décision de modération
 * ou de gouvernance du catalogue passe donc ici avant de s'appliquer. Un seul endroit, pour
 * que la règle ne dépende pas de la mémoire de chaque service.
 */
@Component
public class ModeratorGuard {

    private final UserRepository users;

    public ModeratorGuard(UserRepository users) {
        this.users = users;
    }

    public void exigerUnModerateurActif(UUID userId) {
        users.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .filter(u -> u.getRole() == UserRole.MODERATOR || u.getRole() == UserRole.ADMIN)
                .orElseThrow(() -> new ApiException(ErrorCode.FORBIDDEN,
                        "Vous n'avez pas accès à cette action"));
    }
}
