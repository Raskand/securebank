-- Gün 17 fix (denetim): iki düzeltme. V5 ve V6 çalışmış migration'lar, değiştirilmez; düzeltme yeni dosyada.

-- 1) Günlük limit TAMAMLANMA gününe göre. Önceden toplam created_at gününe göre alınıyordu: bugün başlatılıp yarın
-- onaylanan OTP'li transfer hiçbir günün toplamına girmiyordu (başlatıldığı gün PENDING_OTP, onaylandığı gün
-- "dünün" işlemi). Mevcut tamamlanmış işlemler için tamamlanma = oluşturulma.
ALTER TABLE transactions ADD COLUMN completed_at TIMESTAMPTZ;
UPDATE transactions SET completed_at = created_at WHERE status = 'COMPLETED';

CREATE OR REPLACE FUNCTION fn_daily_transfer_total(p_account_id UUID, p_day DATE)
    RETURNS NUMERIC(19, 2)
    LANGUAGE sql
    STABLE
AS
$$
SELECT COALESCE(SUM(t.amount), 0)::NUMERIC(19, 2)
FROM transactions t
WHERE t.from_account_id = p_account_id
  AND t.status = 'COMPLETED'
  AND COALESCE(t.completed_at, t.created_at) >= (p_day::timestamp AT TIME ZONE 'Europe/Istanbul')
  AND COALESCE(t.completed_at, t.created_at) < ((p_day + 1)::timestamp AT TIME ZONE 'Europe/Istanbul');
$$;

-- 2) Döviz alanları ya hep birlikte dolu ya hep birlikte boş. V5'teki CHECK "a IS NULL AND b IS NULL ..." OR
-- "a > 0 AND ..." biçimindeydi: credited_amount dolu, diğer ikisi NULL ise ifade NULL olur ve CHECK yalnızca FALSE'u
-- reddettiği için yarım kayıt geçerdi. num_nonnulls NULL üretmez.
ALTER TABLE transactions DROP CONSTRAINT ck_transactions_fx;
ALTER TABLE transactions ADD CONSTRAINT ck_transactions_fx CHECK (
    num_nonnulls(credited_amount, credited_currency, fx_rate) IN (0, 3)
    AND (credited_amount IS NULL OR (credited_amount > 0 AND credited_currency IN ('TRY', 'USD', 'EUR')
                                     AND credited_currency <> currency AND fx_rate > 0))
);
