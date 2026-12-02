# SecureBank önyüz

React 19 + TypeScript + Vite 8 + MUI 9 + React Router 8 + TanStack Query 5.

## Komutlar

| Komut | Ne yapar |
|---|---|
| `npm install` | Bağımlılıkları kurar (ilk sefer) |
| `npm run dev` | Geliştirme sunucusu: http://localhost:5173 |
| `npm run lint` | ESLint |
| `npm run format` / `format:check` | Prettier ile biçimlendir / kontrol et |
| `npm run typecheck` | TypeScript tip kontrolü |
| `npm test` | Vitest (izleme modu); CI'da `npm test -- --run` |
| `npm run build` | Üretim derlemesi (`dist/`) |

## Klasör yapısı

```
src/
├── main.tsx              # giriş noktası: router + sağlayıcılar
├── AppProviders.tsx      # tema + TanStack Query (testler de bunu kullanır)
├── routes.tsx            # tüm route ağacı
├── theme.ts              # banka teması, Türkçe locale
├── layouts/              # AppLayout (AppBar + sol menü), AuthLayout (login/register)
├── pages/                # her route için bir ekran
├── components/           # ortak bileşenler, menü tanımı
├── lib/                  # queryClient, format yardımcıları (maskIban)
└── test/                 # Vitest kurulumu, renderRoute yardımcısı
```

Ayrıntılı açıklama: [`docs/onyuz/gun-01-JOB-85-iskelet.md`](../docs/onyuz/gun-01-JOB-85-iskelet.md)
