package com.rakire.media;

import org.springframework.stereotype.Component;

/** Transforme une clé du stockage objet en URL publique (CDN). */
@Component
public class MediaUrls {

    private final String baseUrl;

    public MediaUrls(MediaProperties properties) {
        String base = properties.baseUrl();
        this.baseUrl = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    public String url(String key) {
        return key == null ? null : baseUrl + "/" + key;
    }
}
