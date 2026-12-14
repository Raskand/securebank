import IconButton from '@mui/material/IconButton';
import InputAdornment from '@mui/material/InputAdornment';
import TextField, { type TextFieldProps } from '@mui/material/TextField';
import { Eye, EyeOff } from 'lucide-react';
import { useState } from 'react';

type Props = Omit<TextFieldProps, 'type'> & {
  /** "current-password" (giriş) ya da "new-password" (kayıt): parola yöneticisi doğru öneriyi yapsın. */
  autoComplete: 'current-password' | 'new-password';
};

/**
 * Gün 13: şifre alanı + göster/gizle. Düğme `aria-pressed` ile durumunu söyler, etiketi değişmez ("Şifreyi göster"):
 * ekran okuyucu "Şifreyi göster, basılı" der. Göster/gizle odak kaybettirmesin diye `onMouseDown` engellenir.
 */
export function PasswordField({ autoComplete, slotProps, ...props }: Props) {
  const [visible, setVisible] = useState(false);
  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      autoComplete={autoComplete}
      slotProps={{
        ...slotProps,
        input: {
          endAdornment: (
            <InputAdornment position="end">
              <IconButton
                aria-label="Şifreyi göster"
                aria-pressed={visible}
                edge="end"
                onClick={() => {
                  setVisible((v) => !v);
                }}
                onMouseDown={(e) => {
                  e.preventDefault();
                }}
              >
                {visible ? <EyeOff size={18} aria-hidden /> : <Eye size={18} aria-hidden />}
              </IconButton>
            </InputAdornment>
          ),
        },
      }}
    />
  );
}
