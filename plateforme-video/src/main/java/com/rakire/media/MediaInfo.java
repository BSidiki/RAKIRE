package com.rakire.media;

import java.time.Duration;

/**
 * Ce que le fichier est réellement, lu dans ses octets et non dans ce que le client déclare.
 *
 * @param hasVideo un fichier audio renommé en .mp4 n'a pas de flux vidéo
 */
public record MediaInfo(Duration duration, int width, int height, String videoCodec,
                        String audioCodec, boolean hasVideo) {

    public boolean estVerticale() {
        return height > width;
    }
}
