CREATE TABLE users (
    id              UUID PRIMARY KEY,
    email           VARCHAR(160) NOT NULL UNIQUE,
    full_name       VARCHAR(160) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    role            VARCHAR(32)  NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE products (
    id              UUID PRIMARY KEY,
    sku             VARCHAR(64)    NOT NULL UNIQUE,
    name            VARCHAR(180)   NOT NULL,
    category        VARCHAR(80)    NOT NULL,
    warehouse_code  VARCHAR(32)    NOT NULL,
    available_qty   INTEGER        NOT NULL,
    reserved_qty    INTEGER        NOT NULL DEFAULT 0,
    unit_price      NUMERIC(12, 2) NOT NULL,
    version         BIGINT         NOT NULL DEFAULT 0,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE orders (
    id              UUID PRIMARY KEY,
    idempotency_key VARCHAR(120)   UNIQUE,
    customer_name   VARCHAR(160)   NOT NULL,
    customer_email  VARCHAR(160)   NOT NULL,
    shipping_city   VARCHAR(120)   NOT NULL,
    status          VARCHAR(40)    NOT NULL,
    total_amount    NUMERIC(12, 2) NOT NULL,
    failure_reason  VARCHAR(500),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_orders_status ON orders(status);
CREATE INDEX idx_orders_created_at ON orders(created_at DESC);

CREATE TABLE order_items (
    id              UUID PRIMARY KEY,
    order_id        UUID           NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id      UUID           NOT NULL REFERENCES products(id),
    sku             VARCHAR(64)    NOT NULL,
    product_name    VARCHAR(180)   NOT NULL,
    quantity        INTEGER        NOT NULL,
    unit_price      NUMERIC(12, 2) NOT NULL
);

CREATE INDEX idx_order_items_order_id ON order_items(order_id);

CREATE TABLE order_timeline (
    id              UUID PRIMARY KEY,
    order_id        UUID         NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    event_type      VARCHAR(64)  NOT NULL,
    stage           VARCHAR(40)  NOT NULL,
    message         VARCHAR(500) NOT NULL,
    occurred_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_order_timeline_order_id ON order_timeline(order_id, occurred_at ASC);

CREATE TABLE shipments (
    id              UUID PRIMARY KEY,
    order_id        UUID         NOT NULL UNIQUE REFERENCES orders(id) ON DELETE CASCADE,
    tracking_number VARCHAR(80)  NOT NULL UNIQUE,
    carrier         VARCHAR(64)  NOT NULL,
    warehouse_code  VARCHAR(32)  NOT NULL,
    status          VARCHAR(40)  NOT NULL,
    dispatched_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY,
    aggregate_type  VARCHAR(64)  NOT NULL,
    aggregate_id    VARCHAR(120) NOT NULL,
    topic           VARCHAR(120) NOT NULL,
    event_type      VARCHAR(80)  NOT NULL,
    payload         TEXT         NOT NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at    TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_outbox_status_created ON outbox_events(status, created_at ASC);

CREATE TABLE processed_events (
    event_id        VARCHAR(120) NOT NULL,
    consumer_group  VARCHAR(120) NOT NULL,
    processed_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (event_id, consumer_group)
);

CREATE TABLE dead_letter_events (
    id              UUID PRIMARY KEY,
    original_topic  VARCHAR(120) NOT NULL,
    dlt_topic       VARCHAR(140) NOT NULL,
    event_key       VARCHAR(120),
    payload         TEXT         NOT NULL,
    error_message   VARCHAR(1000) NOT NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    replayed_at     TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_dlt_status_created ON dead_letter_events(status, created_at DESC);
