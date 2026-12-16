import CssBaseline from '@mui/material/CssBaseline';
import GlobalStyles from '@mui/material/GlobalStyles';
import { StyledEngineProvider, ThemeProvider } from '@mui/material/styles';
import { QueryClientProvider, type QueryClient } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import type { Resolver } from './services/container/ServiceContainer';
import { AppErrorBoundary } from './shared/system/AppErrorBoundary';
import { AvailabilityBanner } from './shared/system/AvailabilityBanner';
import { MutationErrorNotifier } from './shared/system/MutationErrorNotifier';
import { NotificationCenter } from './shared/system/NotificationCenter';
import { ServiceContainerProvider } from './services/container/ServiceContainerProvider';
import { AuthProvider } from './features/auth/AuthProvider';
import { theme } from './theme';

type Props = {
  container: Resolver;
  queryClient: QueryClient;
  children: ReactNode;
};

/**
 * Uygulamanın ve testlerin ortak sağlayıcıları.
 * Container ve QueryClient dışarıdan verilir: uygulama gerçek/mock container'ı, testler kendi
 * container'ını ve her test için temiz bir QueryClient'ı verir.
 *
 * StyledEngineProvider enableCssLayer: MUI stillerini `@layer mui` içine koyar. Böylece
 * Tailwind utility'leri (`@layer utilities`) MUI'yi her zaman ezebilir, sıralama tahmin edilebilir olur.
 */
export function AppProviders({ container, queryClient, children }: Props) {
  return (
    <ServiceContainerProvider container={container}>
      <QueryClientProvider client={queryClient}>
        <StyledEngineProvider enableCssLayer>
          {/*
            Katman sırası emotion'ın İLK global stili olmalı: emotion stillerini <head>'in en başına ekler,
            index.html'deki ya da CSS dosyasındaki bildirimden bile önce. Bu satır olmazsa "mui" ilk bildirilen,
            yani en zayıf katman olur ve Tailwind'in reset'i (* { padding: 0 }) MUI boşluklarını siler.
          */}
          <GlobalStyles styles="@layer theme, base, mui, components, utilities;" />
          <ThemeProvider theme={theme}>
            <CssBaseline />
            <AvailabilityBanner />
            {/* Gün 10: route dışındaki render hataları (route içindekiler errorElement'te) */}
            <AppErrorBoundary>
              {/* Gün 15: oturum durumu (açılışta refresh ile geri yüklenir) */}
              <AuthProvider>{children}</AuthProvider>
            </AppErrorBoundary>
            <NotificationCenter />
            <MutationErrorNotifier />
          </ThemeProvider>
        </StyledEngineProvider>
      </QueryClientProvider>
    </ServiceContainerProvider>
  );
}
