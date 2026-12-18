#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
src="$root/gym/.upstream"
revision=97f0c91925106f505838e22e7cdc9ce49a323deb
mkdir -p "$src"
if [[ ! -d "$src/.git" ]]; then
    git -C "$src" init -q
    git -C "$src" remote add origin https://github.com/DuarteSantos8/openGym.git
    git -C "$src" sparse-checkout init --cone
    git -C "$src" sparse-checkout set frontend api/coach scripts
fi
if ! git -C "$src" cat-file -e "$revision^{commit}" 2>/dev/null; then
    git -C "$src" fetch --filter=blob:none --depth=1 origin refs/tags/v1.4.6
fi
# This is a generated, ignored checkout. Restore our previous overlay before applying it again.
git -C "$src" checkout --detach --force "$revision"
cd "$src/frontend"
npm ci --no-audit --no-fund
python3 "$root/tools/prepare_gym.py" "$src"
# A leitura de treino escrito é do Repique: o build para se ela quebrar.
npx --no-install vitest run src/lib/texto-plano.test.js src/lib/boot.test.js
VITE_MOBILE=1 npm run build
npx --no-install cap sync android
test -s android/app/src/main/assets/public/index.html
