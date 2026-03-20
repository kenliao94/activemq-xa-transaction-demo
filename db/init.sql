-- Orders table persisted by the application inside XA transactions
CREATE TABLE IF NOT EXISTS orders (
    id          BIGSERIAL PRIMARY KEY,
    reference   VARCHAR(64)  NOT NULL UNIQUE,
    item        VARCHAR(255) NOT NULL,
    quantity    INT          NOT NULL,
    status      VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- Audit log written by the JMS consumer inside a separate XA transaction
CREATE TABLE IF NOT EXISTS order_audit (
    id          BIGSERIAL PRIMARY KEY,
    order_ref   VARCHAR(64)  NOT NULL,
    event       VARCHAR(255) NOT NULL,
    recorded_at TIMESTAMP    NOT NULL DEFAULT NOW()
);
