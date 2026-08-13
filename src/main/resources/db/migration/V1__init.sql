-- Multi-tenant 3PL schema. TEXT (not JSONB) so the same migration runs on Postgres and H2 tests.
-- Isolation is tenant_id on every operational table + composite indexes starting with tenant_id.

CREATE TABLE tenants (
    id UUID PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(128) NOT NULL,
    default_currency CHAR(3) NOT NULL DEFAULT 'USD',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE api_clients (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    client_id VARCHAR(64) NOT NULL UNIQUE,
    secret_hash VARCHAR(120) NOT NULL,
    roles VARCHAR(128) NOT NULL DEFAULT 'ops'
);

CREATE TABLE inventory_items (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    sku VARCHAR(64) NOT NULL,
    location_code VARCHAR(32) NOT NULL,
    quantity INT NOT NULL,
    reserved INT NOT NULL DEFAULT 0,
    supplier_code VARCHAR(64) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_inventory_tenant_sku_loc UNIQUE (tenant_id, sku, location_code)
);

CREATE INDEX idx_inventory_tenant_sku ON inventory_items (tenant_id, sku);
CREATE INDEX idx_inventory_tenant_location ON inventory_items (tenant_id, location_code);

CREATE TABLE waves (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    wave_number VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL,
    released_at TIMESTAMP,
    CONSTRAINT uq_wave_tenant_number UNIQUE (tenant_id, wave_number)
);

CREATE TABLE wave_lines (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    wave_id UUID NOT NULL REFERENCES waves (id),
    sku VARCHAR(64) NOT NULL,
    quantity INT NOT NULL,
    supplier_code VARCHAR(64) NOT NULL
);

CREATE INDEX idx_wave_lines_wave ON wave_lines (tenant_id, wave_id);

CREATE TABLE pricing_rules (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    service_type VARCHAR(32) NOT NULL,
    supplier_code VARCHAR(64),
    unit VARCHAR(24) NOT NULL,
    rate NUMERIC(12, 4) NOT NULL,
    currency CHAR(3) NOT NULL,
    payment_terms_days INT NOT NULL DEFAULT 30,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    currency CHAR(3) NOT NULL,
    status VARCHAR(24) NOT NULL,
    subtotal NUMERIC(14, 2) NOT NULL DEFAULT 0,
    due_date DATE,
    idempotency_key VARCHAR(80) NOT NULL,
    CONSTRAINT uq_invoice_idempotency UNIQUE (tenant_id, idempotency_key)
);

CREATE TABLE invoice_lines (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    invoice_id UUID NOT NULL REFERENCES invoices (id),
    supplier_code VARCHAR(64) NOT NULL,
    service_type VARCHAR(32) NOT NULL,
    description VARCHAR(256) NOT NULL,
    quantity NUMERIC(14, 4) NOT NULL,
    unit_rate NUMERIC(12, 4) NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    currency CHAR(3) NOT NULL
);

CREATE TABLE jobs (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    type VARCHAR(48) NOT NULL,
    status VARCHAR(24) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 3,
    payload VARCHAR(512) NOT NULL,
    last_error VARCHAR(512),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants (id),
    actor VARCHAR(128) NOT NULL,
    source VARCHAR(24) NOT NULL,
    tool VARCHAR(64) NOT NULL,
    arguments_text VARCHAR(1024) NOT NULL,
    result_text VARCHAR(2048),
    status VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(80),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Fixed demo tenants so tests and curl examples stay stable.
INSERT INTO tenants (id, code, name, default_currency) VALUES
    ('11111111-1111-1111-1111-111111111111', 'ACME', 'Acme 3PL', 'USD'),
    ('22222222-2222-2222-2222-222222222222', 'GLOBEX', 'Globex Logistics', 'EUR');

INSERT INTO inventory_items (id, tenant_id, sku, location_code, quantity, reserved, supplier_code) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1', '11111111-1111-1111-1111-111111111111', 'WIDGET-100', 'Aisle-A', 50, 0, 'ACME-SUP'),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2', '11111111-1111-1111-1111-111111111111', 'WIDGET-200', 'Aisle-B', 10, 0, 'ACME-SUP'),
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1', '22222222-2222-2222-2222-222222222222', 'WIDGET-100', 'Aisle-Z', 999, 0, 'GLOBEX-SUP');

INSERT INTO waves (id, tenant_id, wave_number, status) VALUES
    ('cccccccc-cccc-cccc-cccc-ccccccccccc1', '11111111-1111-1111-1111-111111111111', 'W-100', 'OPEN'),
    ('cccccccc-cccc-cccc-cccc-ccccccccccc2', '22222222-2222-2222-2222-222222222222', 'W-100', 'OPEN');

INSERT INTO wave_lines (id, tenant_id, wave_id, sku, quantity, supplier_code) VALUES
    ('dddddddd-dddd-dddd-dddd-ddddddddddd1', '11111111-1111-1111-1111-111111111111', 'cccccccc-cccc-cccc-cccc-ccccccccccc1', 'WIDGET-100', 5, 'ACME-SUP'),
    ('dddddddd-dddd-dddd-dddd-ddddddddddd2', '22222222-2222-2222-2222-222222222222', 'cccccccc-cccc-cccc-cccc-ccccccccccc2', 'WIDGET-100', 1, 'GLOBEX-SUP');

INSERT INTO pricing_rules (id, tenant_id, service_type, supplier_code, unit, rate, currency, payment_terms_days, active) VALUES
    ('eeeeeeee-eeee-eeee-eeee-eeeeeeeeeee1', '11111111-1111-1111-1111-111111111111', 'STORAGE', NULL, 'UNIT_DAY', 0.1000, 'USD', 30, TRUE),
    ('eeeeeeee-eeee-eeee-eeee-eeeeeeeeeee2', '11111111-1111-1111-1111-111111111111', 'PICK', NULL, 'EACH', 1.5000, 'USD', 30, TRUE),
    ('eeeeeeee-eeee-eeee-eeee-eeeeeeeeeee3', '22222222-2222-2222-2222-222222222222', 'STORAGE', NULL, 'UNIT_DAY', 0.0800, 'EUR', 15, TRUE),
    ('eeeeeeee-eeee-eeee-eeee-eeeeeeeeeee4', '22222222-2222-2222-2222-222222222222', 'PICK', NULL, 'EACH', 1.2500, 'EUR', 15, TRUE);
