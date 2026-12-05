package com.rakire.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter @NoArgsConstructor @AllArgsConstructor @EqualsAndHashCode
public class FollowId implements Serializable {

    @Column(name = "follower_id")
    private UUID followerId;

    @Column(name = "followee_id")
    private UUID followeeId;
}
