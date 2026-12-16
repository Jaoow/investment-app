package dev.jaoow.investmentapp.application.exception;

import java.util.List;

/** No valid, fresh quote for one or more held positions, so the portfolio cannot be valued without inventing prices. */
public class PositionQuotesUnavailableException extends MarketDataUnavailableException {

    private final List<String> tickers;

    public PositionQuotesUnavailableException(List<String> tickers) {
        super("Cotação indisponível ou desatualizada para ativos da carteira: " + String.join(", ", tickers)
                + ". A simulação não usa preços estimados; tente novamente quando as cotações forem atualizadas.");
        this.tickers = List.copyOf(tickers);
    }

    public List<String> getTickers() {
        return tickers;
    }
}
