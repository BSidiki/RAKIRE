package com.rakire.domain.notification;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Absence de ligne = valeurs par défaut (push et in-app activés). */
@Entity
@Table(name = "notification_preferences")
@Getter @Setter @NoArgsConstructor
public class NotificationPreference {

    @EmbeddedId
    private NotificationPreferenceId id;

    @Column(nullable = false)
    private boolean push = true;

    @Column(name = "in_app", nullable = false)
    private boolean inApp = true;
}
