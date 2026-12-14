-- Gün 10: ilk şema. Şemayı Flyway yönetir; Hibernate sadece doğrular (ddl-auto: validate).
-- Kural: bir kez main'e giren migration DEĞİŞTİRİLMEZ (Flyway checksum'ı tutar); değişiklik = yeni V<n> dosyası.

CREATE TABLE users (
    id            UUID         PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,           -- BCrypt (Gün 13); düz şifre ASLA
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('CUSTOMER', 'ADMIN')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_username UNIQUE (username)
);

CREATE TABLE accounts (
    id         UUID          PRIMARY KEY,
    iban       VARCHAR(34)   NOT NULL,
    owner_id   UUID          NOT NULL REFERENCES users (id),
    currency   VARCHAR(3)    NOT NULL CHECK (currency IN ('TRY', 'USD', 'EUR')),
    -- Para: NUMERIC(19,2), asla FLOAT/DOUBLE (ikili kayan nokta 0.1'i tam tutamaz). Java tarafı BigDecimal.
    balance    NUMERIC(19, 2) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    status     VARCHAR(10)   NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    -- Optimistic locking sayacı: Gün 11'de entity'de @Version ile eşlenecek (şema şimdiden hazır)
    version    BIGINT        NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_accounts_iban UNIQUE (iban)
);
-- findByOwnerId: "hesaplarım" her ekranda. FK sütunlarına PostgreSQL otomatik index AÇMAZ (MySQL'in aksine).
CREATE INDEX ix_accounts_owner_id ON accounts (owner_id);

CREATE TABLE transactions (
    id              UUID          PRIMARY KEY,
    from_account_id UUID          NOT NULL REFERENCES accounts (id),
    to_account_id   UUID          NOT NULL REFERENCES accounts (id),
    amount          NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency        VARCHAR(3)    NOT NULL CHECK (currency IN ('TRY', 'USD', 'EUR')),
    status          VARCHAR(10)   NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    description     VARCHAR(140),
    -- Aynı Idempotency-Key ile ikinci transfer DB seviyesinde de imkânsız (uygulama kontrolünü atlatan yarışa karşı
    -- son savunma). NULL'lar UNIQUE'i ihlal etmez: anahtarsız (ör. seed) işlemler serbest.
    idempotency_key VARCHAR(100),
    request_hash    VARCHAR(64),                    -- aynı anahtar + farklı istek → 422 (SHA-256, hex)
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_transactions_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_transactions_distinct_accounts CHECK (from_account_id <> to_account_id)
);
CREATE INDEX ix_transactions_to_account_id ON transactions (to_account_id);
-- (from_account_id, created_at) bileşik index'i Gün 12'de EXPLAIN ile birlikte geliyor

CREATE TABLE audit_logs (
    id         BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    action     VARCHAR(50)   NOT NULL,              -- TRANSFER, LOGIN_SUCCESS, LOGIN_FAILURE (Gün 13) ...
    principal  VARCHAR(50),                         -- işlemi yapan kullanıcı adı (giriş denemesinde yazılan ad)
    detail     VARCHAR(500)  NOT NULL,              -- IBAN'lar MASKELİ
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_logs_created_at ON audit_logs (created_at);
