import AccountBalanceIcon from '@mui/icons-material/AccountBalance';
import { Outlet } from 'react-router';

/** Giriş / kayıt ekranları: menüsüz, ortalanmış kart. Yerleşim Tailwind, ikon MUI. */
export function AuthLayout() {
  return (
    <main className="grid min-h-screen place-items-center bg-canvas p-4">
      <div className="card w-full max-w-md p-8">
        <div className="mb-6 flex items-center gap-2 text-primary">
          <AccountBalanceIcon aria-hidden />
          <span className="text-lg font-bold">SecureBank</span>
        </div>
        <Outlet />
      </div>
    </main>
  );
}
