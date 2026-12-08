import js from '@eslint/js';
import prettier from 'eslint-config-prettier';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import { defineConfig, globalIgnores } from 'eslint/config';
import globals from 'globals';
import tseslint from 'typescript-eslint';

export default defineConfig([
  globalIgnores(['dist', 'coverage', 'public/mockServiceWorker.js']),
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      js.configs.recommended,
      // Tip bilgisini kullanan katı kurallar: await edilmemiş promise, gereksiz koşul, any sızıntısı...
      tseslint.configs.strictTypeChecked,
      tseslint.configs.stylisticTypeChecked,
      reactHooks.configs.flat['recommended-latest'],
      reactRefresh.configs.vite,
    ],
    languageOptions: {
      ecmaVersion: 2023,
      globals: globals.browser,
      parserOptions: {
        projectService: true,
        tsconfigRootDir: import.meta.dirname,
      },
    },
    rules: {
      // dangerouslySetInnerHTML XSS riski taşır: bankacılık arayüzünde yasak.
      'no-restricted-syntax': [
        'error',
        {
          selector: "JSXAttribute[name.name='dangerouslySetInnerHTML']",
          message: 'dangerouslySetInnerHTML kullanma (XSS riski).',
        },
      ],
      // Tip importları `import type` ile: derleme çıktısında iz bırakmaz.
      '@typescript-eslint/consistent-type-imports': ['error', { fixStyle: 'inline-type-imports' }],
      // Union/enum üzerinde switch'te eksik case → hata.
      '@typescript-eslint/switch-exhaustiveness-check': [
        'error',
        { considerDefaultExhaustiveForUnions: true },
      ],
      // React'te `onClick={() => setOpen(false)}` gibi kısa ok fonksiyonlarına izin ver.
      '@typescript-eslint/no-confusing-void-expression': ['error', { ignoreArrowShorthand: true }],
      '@typescript-eslint/consistent-type-definitions': 'off',
      '@typescript-eslint/no-non-null-assertion': 'error',
    },
  },
  {
    // Katman kuralı (Gün 7 fix denetimi): shared hiçbir feature'ı, sayfayı ya da layout'u bilmez. README'de yazan
    // kural elle değil makineyle korunur; ihlal lint'te (ve CI'da) hata verir.
    files: ['src/shared/**/*.{ts,tsx}'],
    ignores: ['src/shared/**/*.test.{ts,tsx}'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['**/features/**', '**/pages/**', '**/layouts/**'],
              message:
                'shared/ katmanı feature, sayfa ya da layout import edemez (bağımlılık yönü: pages → features → shared).',
            },
          ],
        },
      ],
    },
  },
  prettier, // Prettier ile çakışan biçim kurallarını kapatır; her zaman en sonda olmalı
]);
