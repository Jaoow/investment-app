ALTER TABLE portfolio_asset_preference
    DROP CONSTRAINT ck_portfolio_asset_preference_price_ceiling;

ALTER TABLE portfolio_asset_preference
    ADD CONSTRAINT ck_portfolio_asset_preference_price_ceiling
        CHECK (price_ceiling IS NULL OR price_ceiling >= 0);

ALTER TABLE price_ceiling_history
    DROP CONSTRAINT ck_ceiling_history_previous;

ALTER TABLE price_ceiling_history
    ADD CONSTRAINT ck_ceiling_history_previous
        CHECK (previous_price IS NULL OR previous_price >= 0);

ALTER TABLE price_ceiling_history
    DROP CONSTRAINT ck_ceiling_history_price;

ALTER TABLE price_ceiling_history
    ADD CONSTRAINT ck_ceiling_history_price
        CHECK (price_ceiling IS NULL OR price_ceiling >= 0);
