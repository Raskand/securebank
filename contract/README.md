# API sözleşme örnekleri (Gün 9)

Backend ile önyüz arasındaki JSON sözleşmesinin **tek** örnek kaynağı. Her dosya iki yerden sınanır:

| Taraf | Test | Ne kontrol ediyor |
|---|---|---|
| Backend | `ContractExamplesTest` | Gerçek API yanıtı örnekle **aynı şekilde** mi (aynı alanlar, aynı JSON tipleri: tutar string mi, tarih string mi) |
| Önyüz | `contract.test.ts` | Örnek, önyüzün zod şemasından geçiyor mu (`AccountSchema.parse`, `TransferSchema.parse` …) |

Backend bir alanın adını ya da tipini değiştirirse backend testi, önyüz şemayı değiştirirse önyüz testi kırılır.
Değişiklik bilinçliyse örnek dosya güncellenir ve diğer taraf da aynı PR'da uyarlanır.

Not: Spring, varsayılan değer olan `"type": "about:blank"`'ı JSON'a yazmaz; önyüz şemasında `type` isteğe bağlı.
