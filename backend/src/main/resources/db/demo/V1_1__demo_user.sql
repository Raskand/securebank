-- GEÇİCİ (Gün 10–12): kimlik doğrulama Gün 13'te geliyor; o güne kadar tüm istekler bu kullanıcı adına
-- (DemoCurrentUserProvider ile aynı id). Ayrı bir Flyway konumunda (db/demo): Gün 13'te varsayılan konumlardan
-- çıkarılacak, sadece dev profilinde kalacak. Şifre özeti kullanılamaz bir değer: bu kullanıcı login olamaz.
INSERT INTO users (id, username, password_hash, role)
VALUES ('00000000-0000-0000-0000-000000000001', 'aras', '{noop}kullanilamaz-gun13te-bcrypt', 'CUSTOMER')
ON CONFLICT (id) DO NOTHING;
