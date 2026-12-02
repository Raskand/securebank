import { Outlet } from 'react-router';
import { BrandLogo } from '../components/BrandLogo';

/** Giriş / kayıt ekranları: menüsüz, ortalanmış kart. */
export function AuthLayout() {
  return (
    <main className="grid min-h-screen place-items-center bg-canvas p-4">
      <div className="card w-full max-w-md p-8 shadow-sm">
        <div className="mb-8">
          <BrandLogo />
        </div>
        <Outlet />
      </div>
    </main>
  );
}
