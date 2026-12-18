-- Gün 17: dövizli transfer. Gönderilen tutar (amount, currency) gönderenin para biriminde kalıyor; alıcıya geçen
-- tutar ve kur ayrı sütunlarda. Aynı para birimli işlemde ikisi de NULL (mevcut satırlar değişmez).
ALTER TABLE transactions
    ADD COLUMN credited_amount   NUMERIC(19, 2),
    ADD COLUMN credited_currency VARCHAR(3),
    ADD COLUMN fx_rate           NUMERIC(20, 8),
    ADD CONSTRAINT ck_transactions_fx CHECK (
        (credited_amount IS NULL AND credited_currency IS NULL AND fx_rate IS NULL)
        OR (credited_amount > 0 AND credited_currency IN ('TRY', 'USD', 'EUR') AND credited_currency <> currency
            AND fx_rate > 0)
    );

-- Aylık özet: alıcı için gelen tutar karşı tutar (hesabın kendi para birimi). Gönderen tarafı değişmedi.
CREATE OR REPLACE PROCEDURE sp_monthly_statement(
    IN p_account_id UUID,
    IN p_month DATE,
    INOUT p_total_incoming NUMERIC(19, 2) DEFAULT NULL,
    INOUT p_total_outgoing NUMERIC(19, 2) DEFAULT NULL,
    INOUT p_transaction_count INTEGER DEFAULT NULL
)
    LANGUAGE plpgsql
AS
$$
DECLARE
    v_start TIMESTAMPTZ := (date_trunc('month', p_month)::timestamp AT TIME ZONE 'Europe/Istanbul');
    v_end   TIMESTAMPTZ := ((date_trunc('month', p_month) + INTERVAL '1 month')::timestamp AT TIME ZONE 'Europe/Istanbul');
BEGIN
    SELECT COALESCE(SUM(COALESCE(t.credited_amount, t.amount)) FILTER (WHERE t.to_account_id = p_account_id), 0),
           COALESCE(SUM(t.amount) FILTER (WHERE t.from_account_id = p_account_id), 0),
           COUNT(*)
    INTO p_total_incoming, p_total_outgoing, p_transaction_count
    FROM transactions t
    WHERE (t.from_account_id = p_account_id OR t.to_account_id = p_account_id)
      AND t.status = 'COMPLETED'
      AND t.created_at >= v_start
      AND t.created_at < v_end;
END;
$$;
