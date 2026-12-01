#!/usr/bin/env bash
# Kullanım: ./scripts/yeni-gun.sh <gün numarası>
# main'i günceller ve o günün branch'ini doğru adla açar.
set -euo pipefail

if [ $# -ne 1 ]; then
  echo "Kullanım: $0 <gün 1-20>"; exit 1
fi

GUN=$(printf "%02d" "$1")

case "$GUN" in
  01) B="gun-01/JOB-2-java17-oop";           K="JOB-23" ;;
  02) B="gun-02/JOB-3-modern-java";          K="JOB-26" ;;
  03) B="gun-03/JOB-4-collections-generics"; K="JOB-29" ;;
  04) B="gun-04/JOB-5-exceptions-streams";   K="JOB-32" ;;
  05) B="gun-05/JOB-6-concurrency";          K="JOB-35" ;;
  06) B="gun-06/JOB-7-unit-test";            K="JOB-38" ;;
  07) B="gun-07/JOB-8-hafta1-review";        K="JOB-42" ;;
  08) B="gun-08/JOB-9-spring-boot-docker";   K="JOB-45" ;;
  09) B="gun-09/JOB-10-rest-api";            K="JOB-48" ;;
  10) B="gun-10/JOB-11-jpa-entities";        K="JOB-51" ;;
  11) B="gun-11/JOB-12-transaction-locking"; K="JOB-54" ;;
  12) B="gun-12/JOB-13-sql-procedure";       K="JOB-57" ;;
  13) B="gun-13/JOB-14-auth-login";          K="JOB-60" ;;
  14) B="gun-14/JOB-15-hafta2-review";       K="JOB-64" ;;
  15) B="gun-15/JOB-16-jwt-filter";          K="JOB-67" ;;
  16) B="gun-16/JOB-17-spring-test";         K="JOB-70" ;;
  17) B="gun-17/JOB-18-soap-idempotency";    K="JOB-73" ;;
  18) B="gun-18/JOB-19-kafka-notification";  K="JOB-76" ;;
  19) B="gun-19/JOB-20-gateway-cicd";        K="JOB-79" ;;
  20) B="gun-20/JOB-21-final-review";        K="JOB-81" ;;
  *) echo "Gün 1-20 arasında olmalı"; exit 1 ;;
esac

git checkout main
git pull --ff-only origin main
git checkout -b "$B"

echo ""
echo "✅ Branch açıldı: $B"
FE="JOB-$((84 + 10#$GUN))"
echo "📝 Backend commit: $K feat: <açıklama>"
echo "🖥️  Önyüz commit:   $FE feat(fe): <açıklama>"
echo "🎯 Hedefler: docs/gunluk-hedefler.md → '## Gün $GUN'"
