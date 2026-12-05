package com.rakire.graphql;

import com.rakire.domain.user.User;

import java.util.List;

/**
 * Type GraphQL UserPage. Pagination par curseur, comme toutes les listes de l'API.
 *
 * @param nextCursor à repasser en {@code after} pour la page suivante ; null à la fin
 */
public record UserPage(List<User> items, String nextCursor, boolean hasMore) {

    public static UserPage vide() {
        return new UserPage(List.of(), null, false);
    }
}
