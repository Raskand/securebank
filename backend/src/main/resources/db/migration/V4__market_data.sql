-- ui-refactors-2 (JOB-107): piyasa verisi. Toplayıcı (MarketDataCollector) saatlik yazar, API sadece buradan okur.
-- Tutar/kur NUMERIC: double yok (kur da para gibi; 0.1 + 0.2 sorunu burada da geçerli).

-- Döviz kurları: günlük referans kur (ECB, Frankfurter üzerinden). Çapraz kurlar (USD/TRY = EUR/TRY ÷ EUR/USD) toplama
-- anında hesaplanıp çift olarak yazılır: okuma tarafı hesap yapmaz. Saatlik çekim aynı günü tekrar yazarsa satır güncellenir
-- (ECB günde bir yayınlar; upsert sayesinde tekrar çekmek zararsız).
CREATE TABLE fx_rates (
    base        VARCHAR(3)     NOT NULL,
    quote       VARCHAR(3)     NOT NULL,
    rate_date   DATE           NOT NULL,
    rate        NUMERIC(20, 8) NOT NULL CHECK (rate > 0),
    source      VARCHAR(40)    NOT NULL,
    fetched_at  TIMESTAMPTZ    NOT NULL,
    PRIMARY KEY (base, quote, rate_date)
);

-- BIST 100 bileşenleri. Endeks üç ayda bir değişir: güncelleme yeni bir migration ile (bkz. README "Piyasa verisi").
-- Başlangıç listesi: 2026 4. çeyrek (1 Ekim–31 Aralık 2026) dönemi.
CREATE TABLE stock_symbols (
    symbol      VARCHAR(12)  PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    position    INT          NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE
);

-- Son fiyat (sembol başına tek satır, her toplamada güncellenir)
CREATE TABLE stock_quotes (
    symbol          VARCHAR(12)    PRIMARY KEY REFERENCES stock_symbols (symbol),
    currency        VARCHAR(3)     NOT NULL,
    price           NUMERIC(20, 4) NOT NULL,
    previous_close  NUMERIC(20, 4),
    volume          BIGINT,
    market_time     TIMESTAMPTZ    NOT NULL,
    fetched_at      TIMESTAMPTZ    NOT NULL
);

-- Günlük kapanışlar: tablodaki "değer akışı" grafiği. Bugünün satırı gün içinde son fiyatla güncellenir.
CREATE TABLE stock_daily_closes (
    symbol      VARCHAR(12)    NOT NULL REFERENCES stock_symbols (symbol),
    trade_date  DATE           NOT NULL,
    close       NUMERIC(20, 4) NOT NULL,
    volume      BIGINT,
    PRIMARY KEY (symbol, trade_date)
);

-- Kaynak başına son çalışma: ekranda "son güncelleme" ve veri bayatsa uyarı için
CREATE TABLE market_sync_status (
    source           VARCHAR(20)  PRIMARY KEY,
    last_attempt_at  TIMESTAMPTZ  NOT NULL,
    last_success_at  TIMESTAMPTZ,
    last_error       VARCHAR(500)
);

INSERT INTO stock_symbols (symbol, name, position) VALUES
    ('ASELS', 'Aselsan', 1),
    ('BIMAS', 'BİM Mağazalar', 2),
    ('TUPRS', 'Tüpraş', 3),
    ('THYAO', 'Türk Hava Yolları', 4),
    ('AKBNK', 'Akbank', 5),
    ('YKBNK', 'Yapı ve Kredi Bankası', 6),
    ('EREGL', 'Ereğli Demir Çelik', 7),
    ('KCHOL', 'Koç Holding', 8),
    ('ISCTR', 'İş Bankası (C)', 9),
    ('GARAN', 'Garanti Bankası', 10),
    ('SAHOL', 'Sabancı Holding', 11),
    ('TCELL', 'Turkcell', 12),
    ('ASTOR', 'Astor Enerji', 13),
    ('CCOLA', 'Coca-Cola İçecek', 14),
    ('ENKAI', 'Enka İnşaat', 15),
    ('TAVHL', 'TAV Havalimanları', 16),
    ('SISE', 'Şişecam', 17),
    ('FROTO', 'Ford Otosan', 18),
    ('MGROS', 'Migros', 19),
    ('MPARK', 'MLP Sağlık', 20),
    ('PGSUS', 'Pegasus', 21),
    ('TOASO', 'Tofaş', 22),
    ('SASA', 'SASA Polyester', 23),
    ('EKGYO', 'Emlak Konut GYO', 24),
    ('AEFES', 'Anadolu Efes', 25),
    ('TRALT', 'Türk Altın İşletmeleri', 26),
    ('KRDMD', 'Kardemir (D)', 27),
    ('ENERY', 'Enerya Enerji', 28),
    ('HALKB', 'Halkbank', 29),
    ('ENJSA', 'Enerjisa Enerji', 30),
    ('GUBRF', 'Gübre Fabrikaları', 31),
    ('TTKOM', 'Türk Telekom', 32),
    ('BRSAN', 'Borusan Boru', 33),
    ('AHGAZ', 'Ahlatcı Doğalgaz', 34),
    ('TRMET', 'TR Anadolu Metal Madencilik', 35),
    ('PETKM', 'Petkim', 36),
    ('VAKBN', 'VakıfBank', 37),
    ('AGHOL', 'Anadolu Grubu Holding', 38),
    ('AKSEN', 'Aksa Enerji', 39),
    ('MAVI', 'Mavi Giyim', 40),
    ('OYAKC', 'Oyak Çimento', 41),
    ('GLYHO', 'Global Yatırım Holding', 42),
    ('TKFEN', 'Tekfen Holding', 43),
    ('ALARK', 'Alarko Holding', 44),
    ('ANSGR', 'Anadolu Sigorta', 45),
    ('DOHOL', 'Doğan Holding', 46),
    ('CIMSA', 'Çimsa', 47),
    ('RGYAS', 'Rönesans Gayrimenkul', 48),
    ('TABGD', 'TAB Gıda', 49),
    ('TURSG', 'Türkiye Sigorta', 50),
    ('RYSAS', 'Reysaş Lojistik', 51),
    ('AKSA', 'Aksa Akrilik', 52),
    ('AYGAZ', 'Aygaz', 53),
    ('CVKMD', 'CVK Maden', 54),
    ('SOKM', 'Şok Marketler', 55),
    ('ISMEN', 'İş Yatırım', 56),
    ('TRGYO', 'Torunlar GYO', 57),
    ('ULKER', 'Ülker Bisküvi', 58),
    ('OTKAR', 'Otokar', 59),
    ('TSKB', 'TSKB', 60),
    ('GLRMK', 'Gülermak Ağır Sanayi', 61),
    ('DOAS', 'Doğuş Otomotiv', 62),
    ('ISDMR', 'İskenderun Demir Çelik', 63),
    ('TTRAK', 'Türk Traktör', 64),
    ('ARCLK', 'Arçelik', 65),
    ('CWENE', 'CW Enerji', 66),
    ('TRENJ', 'TR Doğal Enerji', 67),
    ('ALBRK', 'Albaraka Türk', 68),
    ('HEKTS', 'Hektaş', 69),
    ('TCKRC', 'Kıraç Galvaniz', 70),
    ('ECILC', 'Eczacıbaşı İlaç', 71),
    ('CANTE', 'Çan2 Termik', 72),
    ('BTCIM', 'Batıçim', 73),
    ('ANHYT', 'Anadolu Hayat Emeklilik', 74),
    ('GRSEL', 'Gür-Sel Turizm', 75),
    ('SNGYO', 'Sinpaş GYO', 76),
    ('EGEEN', 'Ege Endüstri', 77),
    ('KCAER', 'Kocaer Çelik', 78),
    ('AKFYE', 'Akfen Yenilenebilir Enerji', 79),
    ('TUKAS', 'Tukaş', 80),
    ('BRYAT', 'Borusan Yatırım', 81),
    ('BERA', 'Bera Holding', 82),
    ('ALTNY', 'Altınay Savunma', 83),
    ('ENTRA', 'IC Enterra Yenilenebilir Enerji', 84),
    ('FENER', 'Fenerbahçe Futbol', 85),
    ('ODAS', 'Odaş Elektrik', 86),
    ('EGGUB', 'Ege Gübre', 87),
    ('LMKDC', 'Limak Doğu Anadolu Çimento', 88),
    ('GWIND', 'Galata Wind Enerji', 89),
    ('PAHOL', 'Pasifik Holding', 90),
    ('ECZYT', 'Eczacıbaşı Yatırım', 91),
    ('KARSN', 'Karsan Otomotiv', 92),
    ('KORDS', 'Kordsa', 93),
    ('OBAMS', 'Oba Makarnacılık', 94),
    ('EUREN', 'Europen Endüstri', 95),
    ('ZOREN', 'Zorlu Enerji', 96),
    ('KATMR', 'Katmerciler', 97),
    ('AKCNS', 'Akçansa', 98),
    ('VESTL', 'Vestel', 99),
    ('BINHO', '1000 Yatırımlar Holding', 100);
