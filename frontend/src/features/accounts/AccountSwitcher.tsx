import Button from '@mui/material/Button';
import Menu from '@mui/material/Menu';
import MenuItem from '@mui/material/MenuItem';
import { ArrowUpRight, Check, ChevronDown, Send } from 'lucide-react';
import { useId, useState, type MouseEvent } from 'react';
import { Link } from 'react-router';
import type { Account } from '../../domain/account';
import { CURRENCY_LABEL } from './currency';
import { CurrencyIcon } from './CurrencyIcon';
import { IbanText } from '../../shared/ui/IbanText';
import { MoneyText } from '../../shared/ui/MoneyText';
import { StatusChip } from '../../shared/ui/StatusChip';

type Props = {
  accounts: readonly Account[];
  selected: Account;
  onSelect: (account: Account) => void;
};

/**
 * Seçili hesap kartı + açılır hesap listesi.
 * Kartın üst kısmı bir düğme: tıklayınca altında diğer hesaplar açılır, seçilen kartta kalır.
 * Liste MUI Menu: klavye (ok tuşları, Esc), odak yönetimi ve ARIA hazır.
 */
export function AccountSwitcher({ accounts, selected, onSelect }: Props) {
  // Menü kartın başlığına hizalanır; genişliği tıklama anında ölçülür (render sırasında ref okunmaz).
  const [anchor, setAnchor] = useState<{ el: HTMLElement; width: number } | null>(null);
  const open = anchor !== null;
  const menuId = useId();

  const toggle = (e: MouseEvent<HTMLButtonElement>) => {
    const el = e.currentTarget;
    setAnchor((a) => (a ? null : { el, width: el.offsetWidth }));
  };
  const close = () => setAnchor(null);

  const choose = (account: Account) => {
    onSelect(account);
    close();
  };

  return (
    <section className="card overflow-hidden p-0 shadow-sm" aria-label="Seçili hesap">
      <button
        type="button"
        onClick={toggle}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        aria-label={`Hesap seç: ${selected.currency} hesabı`}
        className="flex w-full items-center gap-3 border-b border-divider px-5 py-4 text-left transition-colors hover:bg-canvas focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary"
      >
        <CurrencyIcon currency={selected.currency} />
        <span className="min-w-0 flex-1">
          <span className="block font-semibold text-fg">
            {selected.currency} hesabı
            <span className="ml-2 hidden text-sm font-normal text-fg-muted sm:inline">
              {CURRENCY_LABEL[selected.currency]}
            </span>
          </span>
          <span className="flex min-w-0">
            {/* Gün 20: display sınıfı IbanText'in kendi inline-flex'iyle çakışmasın diye sarmalayıcıda */}
            <IbanText iban={selected.iban} className="text-sm text-fg-muted" />
          </span>
        </span>
        <StatusChip status={selected.status} />
        <ChevronDown
          size={20}
          aria-hidden
          className={`shrink-0 text-fg-muted transition-transform ${open ? 'rotate-180' : ''}`}
        />
      </button>

      <div className="px-5 py-6">
        <div className="mb-4 flex min-w-0 items-center gap-1 text-sm text-fg-muted">
          <span>IBAN</span>
          <IbanText iban={selected.iban} copyable />
        </div>
        <p className="text-sm font-medium text-fg-muted">Kullanılabilir bakiye</p>
        <p className="mt-1 text-4xl font-semibold tracking-tight text-fg">
          <MoneyText money={selected.balance} />
        </p>
        <div className="mt-6 flex flex-wrap gap-3">
          <Button
            variant="contained"
            component={Link}
            to={`/transfer?hesap=${selected.id}`}
            startIcon={<Send size={18} aria-hidden />}
            disabled={selected.status !== 'ACTIVE'}
          >
            Para gönder
          </Button>
          <Button
            variant="outlined"
            component={Link}
            to={`/accounts/${selected.iban}`}
            endIcon={<ArrowUpRight size={18} aria-hidden />}
          >
            Hesap detayı
          </Button>
        </div>
      </div>

      <Menu
        id={menuId}
        anchorEl={anchor?.el}
        open={open}
        onClose={close}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'left' }}
        transformOrigin={{ vertical: 'top', horizontal: 'left' }}
        slotProps={{
          paper: { sx: { mt: 0.5, width: anchor?.width, maxWidth: '100%' } },
          list: { 'aria-label': 'Hesaplarım', sx: { py: 0.5 } },
        }}
      >
        {accounts.map((account) => {
          const isSelected = account.id === selected.id;
          return (
            <MenuItem
              key={account.id}
              selected={isSelected}
              onClick={() => choose(account)}
              sx={{ gap: 1.5, py: 1.25, px: 2 }}
            >
              <CurrencyIcon currency={account.currency} size="sm" />
              <span className="min-w-0 flex-1">
                <span className="flex items-center gap-2 font-medium text-fg">
                  {account.currency} hesabı
                  {account.status !== 'ACTIVE' && <StatusChip status={account.status} />}
                </span>
                <IbanText iban={account.iban} className="block truncate text-xs text-fg-muted" />
              </span>
              <MoneyText money={account.balance} className="text-sm font-semibold text-fg" />
              <Check
                size={18}
                aria-hidden
                className={`shrink-0 text-primary ${isSelected ? '' : 'invisible'}`}
              />
            </MenuItem>
          );
        })}
      </Menu>
    </section>
  );
}
