#!/usr/bin/env bash
# PR koruma kontrolleri (CI "guard" işi). Yerelde: scripts/guard.sh origin/main
#
# 1. Branch güncel mi: PR, main'in son halini içermeli. Eski bir main'den açılmış branch (ör. ui-refactors-2'den
#    önce açılmış) merge edilirse, çakışmalar "benimkini al" diye çözülünce yeni kodu sessizce geri alabilir.
# 2. Flyway migration'ları değişmez: çalışmış bir V*.sql değişirse checksum tutmaz, mevcut veritabanında uygulama
#    açılmaz. Değişiklik her zaman YENİ bir migration ile yapılır.
# 3. Korunan dosyalar (.github/korunan-dosyalar.txt) silinemez/taşınamaz; bilinçliyse "korumali-degisiklik" etiketi.
set -euo pipefail

BASE="${1:-origin/main}"
ALLOW_PROTECTED="${ALLOW_PROTECTED:-false}"
fail=0

# 1) Güncellik
if ! git merge-base --is-ancestor "$BASE" HEAD; then
  echo "::error::Branch $BASE'in son halini içermiyor. 'git fetch && git rebase origin/main' (ya da merge) yapıp tekrar push et."
  echo "Eksik commit'ler:"; git log --oneline HEAD.."$BASE" | head -20
  fail=1
fi

changes="$(git diff --name-status -M "$BASE"...HEAD)"

# 2) Migration değişmezliği: değişen (M), silinen (D) ya da taşınan (R) mevcut migration
while IFS=$'\t' read -r status path rest; do
  [ -z "${status:-}" ] && continue
  case "$path" in
    backend/src/main/resources/db/migration/*|backend/src/main/resources/db/demo/*)
      case "$status" in
        M*|D*|R*)
          echo "::error file=$path::Çalışmış bir Flyway migration'ı değiştirilemez ($status). Yeni bir V<n>__*.sql ekle."
          fail=1 ;;
      esac ;;
  esac
done <<< "$changes"

# 3) Korunan dosyalar
mapfile -t patterns < <(grep -vE '^\s*(#|$)' .github/korunan-dosyalar.txt)
while IFS=$'\t' read -r status path rest; do
  [ -z "${status:-}" ] && continue
  case "$status" in D*|R*) ;; *) continue ;; esac
  for pattern in "${patterns[@]}"; do
    # shellcheck disable=SC2053  # desen eşleşmesi bilinçli (glob)
    if [[ "$path" == $pattern ]]; then
      if [ "$ALLOW_PROTECTED" = "true" ]; then
        echo "::warning file=$path::Korunan dosya $status (korumali-degisiklik etiketiyle izin verildi)"
      else
        echo "::error file=$path::Korunan dosya $status edildi. Bilinçliyse PR'a 'korumali-degisiklik' etiketi ekle ve nedenini yaz."
        fail=1
      fi
    fi
  done
done <<< "$changes"

if [ "$fail" -eq 0 ]; then echo "Koruma kontrolleri geçti."; fi
exit "$fail"
