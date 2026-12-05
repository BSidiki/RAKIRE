package com.rakire.domain.video;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Locale;

@Entity
@Table(name = "hashtags")
@Getter @Setter @NoArgsConstructor
public class Hashtag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String tag;

    public Hashtag(String tag) {
        this.tag = normalize(tag);
    }

    public static String normalize(String raw) {
        String t = raw.trim().toLowerCase(Locale.ROOT);
        return t.startsWith("#") ? t.substring(1) : t;
    }
}
