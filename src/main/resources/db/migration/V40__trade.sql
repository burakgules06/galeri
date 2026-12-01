-- ============================================================================
-- V40: takas (ayni kisiyle ayni gun bir ya da birkac araci verip bir ya da birkac arac almak)
-- Verilen araclar bugunku satis gibi (INCOME -> BALANCE(kisi)), alinan araclar bugunku planli alis gibi
-- (BALANCE(kisi) -> VEHICLE) deftere yazilir. Takasla kapanan kisim odeme planlarinda TRADE yontemli taksittir; takas
-- ara hesabindan gecer: satista BALANCE(kisi) -> TRADE (tahsilat), alista TRADE -> BALANCE(kisi) (odeme). Iki taraf ayni
-- tutarda oldugu icin ara hesabin bakiyesi hep 0. Aradaki fark bugunku odeme yontemleriyle planda kalir.
-- Yeni tablolar; kisitlar genisler, mevcut veri degismez.
-- ============================================================================

CREATE TABLE trade (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID         NOT NULL REFERENCES tenant(id),
    contact_id      UUID         NOT NULL REFERENCES contact(id),
    trade_date      DATE         NOT NULL,
    handled_by_id   UUID         REFERENCES panel_user(id),
    created_by_id   UUID         NOT NULL REFERENCES panel_user(id),
    description     VARCHAR(500),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_trade_tenant ON trade(tenant_id, trade_date DESC);

-- OUT: verdigimiz (stoktan satilan) arac, IN: aldigimiz (yeni kayit) arac; value_cents takas degeri
CREATE TABLE trade_vehicle (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id    UUID         NOT NULL REFERENCES tenant(id),
    trade_id     UUID         NOT NULL REFERENCES trade(id) ON DELETE CASCADE,
    vehicle_id   UUID         NOT NULL REFERENCES vehicle(id),
    direction    VARCHAR(3)   NOT NULL CHECK (direction IN ('OUT', 'IN')),
    value_cents  BIGINT       NOT NULL CHECK (value_cents > 0),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_trade_vehicle_tenant ON trade_vehicle(tenant_id);
CREATE INDEX idx_trade_vehicle_trade ON trade_vehicle(trade_id);
-- Bir arac en fazla bir takasta verilir ve en fazla bir takasla gelir (gelen arac sonra baska takasta verilebilir)
CREATE UNIQUE INDEX uq_trade_vehicle_vehicle ON trade_vehicle(vehicle_id, direction);

-- Takasla kapanan taksit
ALTER TABLE installment DROP CONSTRAINT installment_method_check;
ALTER TABLE installment ADD CONSTRAINT installment_method_check
    CHECK (method IN ('CASH', 'TRANSFER', 'PROMISSORY_NOTE', 'INSTITUTION', 'CHEQUE', 'OPEN_ACCOUNT', 'CREDIT_CARD', 'TRADE'));

-- Takas ara hesabi (galeri basina 1, bakiyesi hep 0)
ALTER TABLE account DROP CONSTRAINT account_type_check;
ALTER TABLE account ADD CONSTRAINT account_type_check
    CHECK (type IN ('CASH', 'BANK', 'BALANCE', 'CAPITAL', 'VEHICLE', 'EXPENSE', 'INCOME', 'OPENING', 'PORTFOLIO', 'TRADE'));

DROP INDEX uq_account_singleton;
CREATE UNIQUE INDEX uq_account_singleton ON account(tenant_id, type)
    WHERE type IN ('CASH', 'EXPENSE', 'INCOME', 'OPENING', 'PORTFOLIO', 'TRADE');
