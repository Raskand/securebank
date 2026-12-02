# SecureBank önyüz

React 19 + TypeScript (strict) + Vite 8 + MUI 9 + Tailwind 4 + React Router 8 + TanStack Query 5 + zod 4.

Varsayılan olarak **sahte servislerle** çalışır (backend gerekmez). Gerçek backend için `.env.local`'a `VITE_API_MODE=http` yaz (bkz. `.env.example`).

## Komutlar

| Komut                             | Ne yapar                                        |
| --------------------------------- | ----------------------------------------------- |
| `npm install`                     | Bağımlılıkları kurar (ilk sefer)                |
| `npm run dev`                     | Geliştirme sunucusu: http://localhost:5173      |
| `npm run lint`                    | ESLint                                          |
| `npm run format` / `format:check` | Prettier ile biçimlendir / kontrol et           |
| `npm run typecheck`               | TypeScript tip kontrolü                         |
| `npm test`                        | Vitest (izleme modu); CI'da `npm test -- --run` |
| `npm run build`                   | Üretim derlemesi (`dist/`)                      |

## Klasör yapısı

```
src/
├── main.tsx                 # giriş: config → container → QueryClient → router
├── AppProviders.tsx         # container + QueryClient + MUI (CSS layer) + tema
├── routes.tsx               # route ağacı
├── theme.ts                 # banka teması (renklerin tek kaynağı, Tailwind de buradan okur)
├── styles/index.css         # Tailwind, @layer sırası, @theme renk köprüsü
├── config/env.ts            # ortam değişkenleri (zod ile doğrulanır)
├── domain/                  # zod şemaları = backend DTO sözleşmesi; tipler şemadan türetilir
├── services/
│   ├── container/           # tipli DI container, token, useService
│   ├── http/                # HttpClient, FetchHttpClient, interceptors, endpoints, hatalar
│   ├── events/              # tipli EventBus, useAppEvent
│   ├── auth/ accounts/ transfers/   # arayüz + Http* + InMemory* gerçekleştirmeler
│   ├── tokens.ts            # tüm servis token'ları
│   └── createAppContainer.ts  # composition root (mock | http)
├── features/accounts/       # query hook'ları, AccountCard
├── layouts/  pages/  components/  lib/
└── test/                    # Vitest kurulumu, renderRoute, createTestContainer
```

Ayrıntılı açıklamalar:

- [`docs/onyuz/gun-01-JOB-85-iskelet.md`](../docs/onyuz/gun-01-JOB-85-iskelet.md): iskelet, routing, layout
- [`docs/onyuz/gun-01-service-container-tailwind.md`](../docs/onyuz/gun-01-service-container-tailwind.md): ServiceContainer, Tailwind, TS kurgusu
- [`docs/onyuz/gun-01-ek-gelistirmeler.md`](../docs/onyuz/gun-01-ek-gelistirmeler.md): interceptor'lar (401 refresh, 403, 503), endpoint'ler, runtime config, zaman aşımı, dosya indirme
