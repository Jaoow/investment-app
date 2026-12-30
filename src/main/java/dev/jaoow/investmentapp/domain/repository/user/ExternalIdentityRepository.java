package dev.jaoow.investmentapp.domain.repository.user;

import dev.jaoow.investmentapp.domain.entity.user.ExternalIdentityLink;
import dev.jaoow.investmentapp.domain.entity.user.ExternalProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExternalIdentityRepository extends JpaRepository<ExternalIdentityLink, UUID> {
    Optional<ExternalIdentityLink> findByProviderAndIssuerAndSubject(ExternalProvider provider, String issuer, String subject);
    Optional<ExternalIdentityLink> findByUserIdAndProvider(Long userId, ExternalProvider provider);
    List<ExternalIdentityLink> findAllByUserEmail(String email);
}