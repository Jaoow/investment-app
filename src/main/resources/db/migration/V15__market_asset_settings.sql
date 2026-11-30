ALTER TABLE market_portfolio_asset ADD COLUMN target_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0;
ALTER TABLE market_portfolio_asset ADD COLUMN price_ceiling NUMERIC(19, 4);
ALTER TABLE market_portfolio_asset ADD COLUMN contribution_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE market_portfolio_asset ADD CONSTRAINT ck_market_asset_target
    CHECK (target_percentage >= 0 AND target_percentage <= 100);
ALTER TABLE market_portfolio_asset ADD CONSTRAINT ck_market_asset_ceiling
    CHECK (price_ceiling IS NULL OR price_ceiling > 0);
