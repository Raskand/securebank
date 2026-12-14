-- Gün 12: günlük transfer toplamı fonksiyonu + onu hızlandıran bileşik index.

-- "Bu hesaptan bugün ne kadar gönderildi?" sorgusu: WHERE from_account_id = ? AND created_at aralığı.
-- Bileşik index'te sıra önemli: önce EŞİTLİK sütunu (from_account_id), sonra ARALIK sütunu (created_at). Tersi
-- (created_at, from_account_id) olsaydı tüm hesapların o günkü işlemleri taranırdı. Bu index from_account_id'li tek
-- sütunlu sorguları da karşılar (sol önek kuralı). EXPLAIN çıktısı: README, Gün 12.
CREATE INDEX ix_transactions_from_account_created_at ON transactions (from_account_id, created_at);

-- Gün sınırları Türkiye saatine göre (bankacılık günü). Fonksiyon STABLE: aynı transaction içinde aynı girdiye aynı
-- sonucu verir (veriyi değiştirmez), planlayıcı buna göre optimize edebilir. LANGUAGE sql: tek sorgu, PL/pgSQL gerekmez.
-- created_at üzerinde fonksiyon YOK (created_at::date = p_day gibi): o zaman index kullanılamazdı ("sargable" değil).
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
  AND t.created_at >= (p_day::timestamp AT TIME ZONE 'Europe/Istanbul')
  AND t.created_at < ((p_day + 1)::timestamp AT TIME ZONE 'Europe/Istanbul');
$$;
