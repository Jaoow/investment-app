package dev.jaoow.investmentapp.domain.repository;

import dev.jaoow.investmentapp.domain.entity.InvestmentMarket;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvestmentMarketRepository extends JpaRepository<InvestmentMarket, String> {
}
