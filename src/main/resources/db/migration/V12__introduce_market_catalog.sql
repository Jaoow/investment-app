CREATE TABLE investment_market (
    code VARCHAR(16) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    country_code VARCHAR(2) NOT NULL,
    currency_code VARCHAR(3) NOT NULL
);

INSERT INTO investment_market (code, name, country_code, currency_code) VALUES
    ('BR', 'Brasil', 'BR', 'BRL'),
    ('US', 'Estados Unidos', 'US', 'USD');

ALTER TABLE portfolio ADD COLUMN market_code VARCHAR(16) NOT NULL DEFAULT 'BR';
ALTER TABLE portfolio ADD CONSTRAINT fk_portfolio_market
    FOREIGN KEY (market_code) REFERENCES investment_market(code);
