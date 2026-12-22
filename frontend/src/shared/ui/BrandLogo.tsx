import { Landmark } from 'lucide-react';

type Props = {
  /** AppBar gibi koyu zeminde açık renk kullan. */
  tone?: 'onDark' | 'onLight';
};

/** Logo: yuvarlatılmış kare içinde ikon + kelime işareti. */
export function BrandLogo({ tone = 'onLight' }: Props) {
  const mark =
    tone === 'onDark'
      ? 'bg-white/15 text-white'
      : 'bg-[#0B3D63] text-white'; /* Gün 20: marka laciverti, iki temada da sabit (koyu temada primary açık mavi) */
  const word = tone === 'onDark' ? 'text-white' : 'text-primary';
  return (
    <span className="inline-flex items-center gap-2.5">
      <span className={`grid size-9 place-items-center rounded-xl ${mark}`}>
        <Landmark size={20} strokeWidth={2} aria-hidden />
      </span>
      <span className={`text-lg font-semibold tracking-tight ${word}`}>SecureBank</span>
    </span>
  );
}
