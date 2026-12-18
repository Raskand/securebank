-- Gün 17: 10.000 TL üstü transferler OTP ile onaylanır. Yeni durumlar: PENDING_OTP (kod bekleniyor, para hareket
-- etmedi) ve CANCELLED (3 hatalı deneme ya da onay anında kurallar sağlanmıyor). 'PENDING_OTP' 11 karakter: sütun
-- genişliyor. V1'deki satır içi CHECK'in adını PostgreSQL verdi (<tablo>_<sütun>_check); kaldırılıp adlı yenisi ekleniyor.
ALTER TABLE transactions DROP CONSTRAINT transactions_status_check;
ALTER TABLE transactions ALTER COLUMN status TYPE VARCHAR(12);
ALTER TABLE transactions ADD CONSTRAINT ck_transactions_status
    CHECK (status IN ('PENDING', 'PENDING_OTP', 'COMPLETED', 'FAILED', 'CANCELLED'));
