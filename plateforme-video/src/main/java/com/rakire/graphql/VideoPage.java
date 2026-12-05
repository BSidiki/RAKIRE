package com.rakire.graphql;

import com.rakire.domain.video.Video;

import java.util.List;

/** Type GraphQL VideoPage. */
public record VideoPage(List<Video> items, String nextCursor, boolean hasMore) {

    public static VideoPage vide() {
        return new VideoPage(List.of(), null, false);
    }
}
