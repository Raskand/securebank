-- Gün 18 (Gün 17 fix denetimi, Sorun 4): V7 günlük limit aralığını COALESCE(completed_at, created_at) üzerinde
-- kurdu. V2'deki (from_account_id, created_at) index'i bu ifade için aralık taraması yapamaz: her transferde, satır
-- kilidi altında, hesabın bütün tamamlanmış geçmişi taranıyordu. İfade index'i aynı ifadeyi anahtar yapar; kısmi
-- (WHERE status = 'COMPLETED') olduğu için de yalnızca toplama giren satırları içerir.
CREATE INDEX ix_transactions_daily_total
    ON transactions (from_account_id, (COALESCE(completed_at, created_at)))
    WHERE status = 'COMPLETED';
