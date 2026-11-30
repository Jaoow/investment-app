ALTER TABLE portfolio ADD COLUMN parent_portfolio_id BIGINT;
ALTER TABLE portfolio ADD CONSTRAINT uk_portfolio_id_user UNIQUE (id, user_id);
ALTER TABLE portfolio ADD CONSTRAINT fk_portfolio_parent
    FOREIGN KEY (parent_portfolio_id, user_id) REFERENCES portfolio(id, user_id);
ALTER TABLE portfolio ADD CONSTRAINT uk_portfolio_parent_market
    UNIQUE (parent_portfolio_id, market_code);
ALTER TABLE portfolio ADD CONSTRAINT ck_portfolio_not_own_parent
    CHECK (parent_portfolio_id IS NULL OR parent_portfolio_id <> id);
