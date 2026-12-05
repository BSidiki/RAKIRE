package com.rakire.domain.video;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "video_renditions")
@Getter @Setter @NoArgsConstructor
public class VideoRendition {

    @EmbeddedId
    private VideoRenditionId id;

    /** Playlist HLS (.m3u8). */
    @Column(name = "playlist_key", nullable = false)
    private String playlistKey;

    @Column(name = "bitrate_kbps", nullable = false)
    private int bitrateKbps;

    @Column(name = "size_bytes")
    private Long sizeBytes;
}
