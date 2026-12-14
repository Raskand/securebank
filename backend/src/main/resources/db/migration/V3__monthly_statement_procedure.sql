-- Gün 12: aylık özet procedure'ü. PostgreSQL'de PROCEDURE (11+) değer DÖNDÜRMEZ; sonuç INOUT/OUT parametrelerle gelir ve
-- CALL bir satır olarak döner. Function'dan farkı: procedure içinde COMMIT/ROLLBACK yapılabilir (toplu işler), SELECT
-- içinde çağrılamaz. Burada transaction kontrolü gerekmiyor; kriter gereği procedure (aynı iş bir function ile de olurdu).
CREATE OR REPLACE PROCEDURE sp_monthly_statement(
    IN p_account_id UUID,
    IN p_month DATE,              -- ayın herhangi bir günü; ayın 1'ine yuvarlanır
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
    -- Sadece gerçekleşmiş (COMPLETED) işlemler: Gün 4 kuralı, ekstre toplamlarıyla aynı
    SELECT COALESCE(SUM(t.amount) FILTER (WHERE t.to_account_id = p_account_id), 0),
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
