package net.likelion.spring4aws.domain.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@Table(name = "members")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true, length = 30)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "avatar_key", length = 255)
    private String avatarKey;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private Member(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public static Member register(String rawUsername, String passwordHash) {
        String normalizedUsername = UsernamePolicy.validateAndNormalize(rawUsername);
        requireHash(passwordHash);
        return new Member(normalizedUsername, passwordHash);
    }

    public void updatePasswordHash(String newPasswordHash) {
        requireHash(newPasswordHash);
        this.passwordHash = newPasswordHash;
    }

    public void updateAvatar(String newAvatarKey) {
        if (newAvatarKey == null || newAvatarKey.isBlank()) {
            throw new IllegalArgumentException("avatarKey must not be blank");
        }
        this.avatarKey = newAvatarKey;
    }

    public void clearAvatar() {
        this.avatarKey = null;
    }

    private static void requireHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
    }
}
