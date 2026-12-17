package com.Author.Fitness.User;

import com.Author.Fitness.Workout.WorkoutEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@NoArgsConstructor
@Getter
@Setter
@AllArgsConstructor
@Builder
@Table(name = "users")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false,unique = true)
    private String username;

    @Column(name = "email", unique = true, nullable = false)
    private String email;

    @Builder.Default
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    @Column(name = "password", nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Role role;

    @Column(name = "created_at", updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "token_version", nullable = false)
    private long tokenVersion;

    @Column(name = "is_demo", nullable = false)
    private boolean demo;

    @Column(name = "demo_expires_at")
    private Instant demoExpiresAt;



    @OneToMany(
            mappedBy = "user",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<WorkoutEntity> workouts;

    public boolean canAuthenticate() {
        if (!emailVerified) {
            return false;
        }

        return !demo || (
                demoExpiresAt != null
                        && demoExpiresAt.isAfter(Instant.now())
        );
    }

    public void changePasswordHash(String encodedPassword) {
        this.password = encodedPassword;
        this.tokenVersion++;
    }

}
