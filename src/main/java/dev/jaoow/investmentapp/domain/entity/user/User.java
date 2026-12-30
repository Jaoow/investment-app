package dev.jaoow.investmentapp.domain.entity.user;


import dev.jaoow.investmentapp.domain.entity.Portfolio;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.util.Date;
import java.util.Set;

@Entity
@Table(name = "_user")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_verification", nullable = false, length = 32)
    private EmailVerification emailVerification = EmailVerification.UNVERIFIED;

    @CreationTimestamp
    @Column(updatable = false)
    private Date createdAt;

    @UpdateTimestamp
    private Date updatedAt;

    @Column(nullable = false)
    private boolean onboardingDismissed = true;

    @Column(nullable = false)
    private boolean onboardingPortfolio;

    @Column(nullable = false)
    private boolean onboardingInvestments;

    @Column(nullable = false)
    private boolean onboardingExplorePortfolio;

    @Column(nullable = false)
    private boolean onboardingGoals;

    @Column(nullable = false)
    private boolean onboardingContributions;

    @Column(nullable = false)
    private boolean onboardingSettings;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "users_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<Role> roles;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<Portfolio> portfolios;
}
