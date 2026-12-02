package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.dto.request.PortfolioRequest;
import dev.jaoow.investmentapp.application.dto.response.PortfolioResponse;
import dev.jaoow.investmentapp.application.dto.response.PortfolioMarketResponse;
import dev.jaoow.investmentapp.application.exception.PortfolioNotFoundException;
import dev.jaoow.investmentapp.application.service.user.UserService;
import dev.jaoow.investmentapp.application.service.movement.PositionLedger;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.InvestmentMarketRepository;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;
import java.util.List;

@Service
public class PortfolioService {

    private final PortfolioRepository portfolioRepository;
    private final ModelMapper modelMapper;
    private final UserService userService;
    private final PositionLedger ledger;
    private final InvestmentMarketRepository marketRepository;

    public PortfolioService(PortfolioRepository portfolioRepository, ModelMapper modelMapper, UserService userService,
                            PositionLedger ledger, InvestmentMarketRepository marketRepository) {
        this.portfolioRepository = portfolioRepository;
        this.modelMapper = modelMapper;
        this.userService = userService;
        this.ledger = ledger;
        this.marketRepository = marketRepository;
    }

    @Transactional(readOnly = true)
    public List<PortfolioResponse> getAllPortfoliosByUser(Pageable pageable, Principal principal) {
        String userEmail = principal.getName();
        return portfolioRepository.findAllByUserEmailAndParentPortfolioIdIsNull(pageable, userEmail)
                .map(portfolio -> modelMapper.map(portfolio, PortfolioResponse.class)).toList();

    }

    @Transactional
    public PortfolioResponse createPortfolio(PortfolioRequest portfolioRequest, Principal principal) {
        Portfolio portfolio = modelMapper.map(portfolioRequest, Portfolio.class);

        User userByEmail = userService.findUserByEmail(principal.getName());
        portfolio.setUser(userByEmail);

        portfolio = portfolioRepository.save(portfolio);
        return modelMapper.map(portfolio, PortfolioResponse.class);
    }

    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    @Transactional(readOnly = true)
    public PortfolioResponse getPortfolioByIdAndUserId(Long portfolioId, Principal principal) {
        String userEmail = principal.getName();
        Portfolio portfolio = portfolioRepository.findByIdAndUserEmail(portfolioId, userEmail).orElse(null);
        if (portfolio == null) {
            throw new PortfolioNotFoundException(portfolioId);
        }
        return modelMapper.map(portfolio, PortfolioResponse.class);
    }

    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    @Transactional(readOnly = true)
    public List<PortfolioMarketResponse> getMarkets(Long portfolioId, Principal principal) {
        Portfolio selected = portfolioRepository.findByIdAndUserEmail(portfolioId, principal.getName())
                .orElseThrow(() -> new PortfolioNotFoundException(portfolioId));
        Long rootId = selected.getParentPortfolioId() == null ? selected.getId() : selected.getParentPortfolioId();
        Portfolio root = portfolioRepository.findByIdAndUserEmail(rootId, principal.getName())
                .orElseThrow(() -> new PortfolioNotFoundException(rootId));
        if (root.getParentPortfolioId() != null) {
            throw new IllegalStateException("Market portfolios cannot have nested parents.");
        }
        List<Portfolio> children = portfolioRepository.findAllByParentPortfolioIdOrderByMarketCode(rootId);
        if (children.stream().anyMatch(child -> !child.getUser().getId().equals(root.getUser().getId())
                || child.getMarketCode().equals(root.getMarketCode()))) {
            throw new IllegalStateException("Market portfolio ownership or market does not match its parent.");
        }
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(root), children.stream())
                .map(portfolio -> {
                    var market = marketRepository.findById(portfolio.getMarketCode())
                            .orElseThrow(() -> new IllegalStateException("Unknown portfolio market: " + portfolio.getMarketCode()));
                    return new PortfolioMarketResponse(portfolio.getId(), rootId, market.getCode(), market.getName(),
                            market.getCountryCode(), market.getCurrencyCode());
                }).toList();
    }

    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#id, authentication)")
    @Transactional
    public PortfolioResponse updatePortfolio(Long id, PortfolioRequest portfolioRequest) {
        Portfolio portfolio = ledger.lock(id);

        portfolio.setName(portfolioRequest.getName());
        portfolio = portfolioRepository.save(portfolio);

        return modelMapper.map(portfolio, PortfolioResponse.class);
    }

    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#id, authentication)")
    @Transactional
    public void deletePortfolio(Long id) {
        Portfolio portfolio = ledger.lock(id);

        for (Portfolio child : portfolioRepository.findAllByParentPortfolioIdOrderByMarketCode(id)) {
            Portfolio lockedChild = ledger.lock(child.getId());
            lockedChild.getAssetMovements().clear();
            portfolioRepository.delete(lockedChild);
        }
        portfolioRepository.flush();
        portfolio.getAssetMovements().clear();
        portfolioRepository.delete(portfolio);
    }
}
