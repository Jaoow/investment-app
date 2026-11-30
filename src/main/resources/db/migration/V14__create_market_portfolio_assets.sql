CREATE TABLE market_portfolio_asset (
    portfolio_id BIGINT NOT NULL REFERENCES portfolio(id) ON DELETE CASCADE,
    symbol VARCHAR(32) NOT NULL,
    name VARCHAR(255) NOT NULL,
    PRIMARY KEY (portfolio_id, symbol)
);
