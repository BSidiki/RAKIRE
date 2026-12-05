package com.rakire.graphql;

import com.rakire.domain.video.Comment;

import java.util.List;

/** Type GraphQL CommentPage. */
public record CommentPage(List<Comment> items, String nextCursor, boolean hasMore) {

    public static CommentPage vide() {
        return new CommentPage(List.of(), null, false);
    }
}
