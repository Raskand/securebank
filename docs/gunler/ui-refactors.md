# UI refactor: Hesaplarım sadeleştirme + Piyasalar

> Branch: `ui-refactors` · İstek: 8 Aralık, Aras · Gün planı dışında, ayrı PR

| Masaüstü | Mobil |
|---|---|
| ![](../onyuz/img/ui-hesaplarim-piyasalar.png) | ![](../onyuz/img/ui-hesaplarim-piyasalar-mobil.png) |

## 1. İstenenler ve yapılanlar

| İstek | Ne yapıldı | Neden / not |
|---|---|---|
| "Hesaplarım" başlığının altındaki statik açıklama kalksın | "Hesabını seç; bakiyeni gör, para gönder." kaldırıldı | |
| "Toplam varlıklar"ın üstündeki sabit kartlar kalksın (hesaplar zaten açılır listede) | Para birimi bazında toplam kartları (`BalanceSummary`) ve `useAccountSummary` kaldırıldı; "Toplam varlıklar" altında sadece hesap seçici | **Not:** bu kartlar Gün 3'ün FE-2 kriteriydi ("para birimi bazında toplam bakiye"). İstek üzerine kaldırıldı; backend sözleşmesi (`GET /accounts/summary`, `AccountService.summary`, MSW handler) yerinde duruyor, gerekirse geri eklenebilir. İlgili iki test de kaldırıldı |
| "Toplam varlıklar"ın altında "Piyasalar" alt başlığı | `features/market/MarketsSection.tsx` | Aynı başlık stili (küçük, büyük harf) |
| USD/TL, EUR/TL, USD/EUR, USD/CNY, EUR/CNY, TL/CNY kartları | `FxCard`: kur (4 hane), 24 saatlik değişim yüzdesi, ok ikonu | Kur gösteriminde 4 hane bankacılık geleneği |
| Her kartın altında artış/azalış grafiği | `Sparkline`: bağımlılıksız SVG, artışta yeşil, düşüşte kırmızı, altında yumuşak dolgu | Grafik kütüphanesi (MUI X Charts vb.) eklemek bu kadar küçük bir grafik için bundle'ı gereksiz büyütürdü |
| Kartlar banner gibi dönsün, elle de değiştirilebilsin | `FxCarousel`: 4 sn'de bir kayar; oklar, nokta göstergeleri, klavye (← →), dokunmatik kaydırma; sondan başa sarar. Ekranda masaüstünde 3, tablette 2, mobilde 1 kart | Ayrıntı §2 |
| Altında piyasa verileri ve en çok işlem gören şirketler, sıralanabilir | `MarketTables`: iki sekme ("En çok işlem görenler", "Piyasa verileri"), MUI X DataGrid, sütun başlığına tıklayınca sıralama. Varsayılan: hacme göre azalan | Ayrıntı §3 |

## 2. Carousel (`FxCarousel`)
Hazır bir carousel kütüphanesi eklenmedi; 6 kart için ~150 satırlık bileşen yeterli ve erişilebilirlik tam kontrolümüzde.

- **Erişilebilirlik (WAI-ARIA carousel deseni, WCAG 2.2.2 "Durdur, Duraklat, Gizle"):**
  - Kendiliğinden hareket eden içerik için görünür bir **Durdur/Oynat** düğmesi var (yasal erişilebilirlik gereği).
  - Fare kartların üstündeyken ya da klavye odağı içerideyken döngü **durur**: kullanıcı okurken kart kaymaz.
  - İşletim sisteminde "hareketi azalt" açıksa otomatik döngü hiç başlamaz, geçiş animasyonu da kapanır.
  - Ekran dışındaki kartlar `inert`: Tab tuşu görünmeyen karta gitmez, ekran okuyucu okumaz.
  - Otomatik dönerken canlı bölge kapalı (her 4 sn'de bir okuma yapmasın), elle değiştirilince "polite".
  - Grafik dekoratif (`aria-hidden`); anlamı kartın metni taşır ("+%0,43, son 24 saatte arttı").
- Ekran daralıp kart sayısı değişince konum geçersiz kalmasın diye konum otomatik sınırlanıyor.

## 3. Sıralanabilir tablolar (`MarketTables`)
- **Sayısal sıralama:** Değerler string (aşağıda neden), DataGrid'in varsayılan sıralaması bu yüzden **alfabetik** olurdu:
  hacimde "9.870.000.000" "14.820.000.000"dan büyük, değişimde "−0,48" "−2,43"ten küçük çıkardı. Sayısal sütunlara
  `compareDecimal` (yeni, `domain/decimal.ts`, BigInt tabanlı) verildi. Test: hacim artan sıralamada en düşük hacimli SISE ilk sırada.
- **Mobil:** dar ekranda şirket adı, hacim ve tür sütunları gizlenir; sembol, fiyat ve değişim ekrana sığar.
- **Bundle:** DataGrid büyük (~580 kB) olduğu için tablolar `React.lazy` ile yükleniyor; Hesaplarım'ın ilk açılışı hafif kalıyor.

## 4. Veri: sözleşme ve servis
- Gerçek piyasa verisi **backend'in işi** (lisanslı veri sağlayıcı, önbellek). Bugün backend'de piyasa ucu yok, bu yüzden
  mevcut mimariyle aynı yoldan gidildi:
  - Sözleşme: `domain/market.ts` (zod). Tek uç: `GET /api/markets/overview` → `{ asOf, fx[], instruments[], mostActive[] }`.
  - `MarketService` arayüzü + `HttpMarketService` + `InMemoryMarketService`; container'a `Tokens.markets` olarak kayıtlı.
  - MSW handler (`requireAuth` ile, uygulama içi ekran).
- **Veri temsilidir, gerçek değildir.** Ekranda "Temsili veri" yazıyor. `mocks/market.ts` deterministik bir rastgele
  yürüyüşle üretildi: çapraz kurlar tutarlı (EUR/TRY ≈ USD/TRY ÷ USD/EUR), 24 saatlik seri son kurda bitiyor, değişim
  yüzdesi seriden hesaplandı. Hisse adları gerçek BIST şirketleri ama fiyat ve hacimler uydurmadır. Seed prod bundle'ına girmiyor (build çıktısı kontrol edildi).
- Kur, fiyat ve yüzdeler **string** (para kuralı): backend `BigDecimal`'ı birebir taşınır, `number` kesinlik kaybı olmaz.
  Biçimlendirme `Intl.NumberFormat` ile string'den doğrudan. Grafik çiziminde `Number()` kullanılıyor; bu sadece çizim
  geometrisi, ekranda gösterilen bir değer değil.
- Veri 60 sn'de bir tazelenir (`refetchInterval`), sekme arka plandayken tazelenmez.
- Hata durumu: piyasa verisi alınamazsa sadece bu bölüm uyarı + "Tekrar dene" gösterir, hesaplar etkilenmez.

## 5. Testler: önyüz 163 (+17, −2)
- `FxCarousel.test.tsx` (6): kart içerikleri ve `inert`, otomatik dönme ve sarma, oklar/noktalar/klavye, Durdur/Oynat,
  fare üstündeyken durma, dokunmatik kaydırma eşiği.
- `MarketsSection.test.tsx` (5): sayfa düzeni (açıklama ve toplam kartları yok, Piyasalar var), hacme göre sayısal sıralama,
  negatif yüzdelerin sıralaması ve Piyasa verileri sekmesi, mobil sütunlar, hata ve tekrar deneme.
- `format.test.ts`, `decimal.test.ts` (`compareDecimal`).
- Kaldırılan 2 test: toplam kartları ve onların hata durumu (bileşen kaldırıldı).

## 6. Backend'e not (Gün 9+)
`GET /markets/overview` için Spring tarafında: veri sağlayıcıdan çekip önbelleğe alan (Gün 13 Redis) bir servis; yanıt
alanları `BigDecimal` → JSON string (`@JsonFormat(shape = STRING)` ya da `WRITE_BIGDECIMAL_AS_PLAIN`); `asOf` ile
verinin ne kadar eski olduğu açıkça bildirilmeli.
