#!/bin/bash
# На сервере: обновить только infrastructure и поднять уже собранные образы.
set -euo pipefail

cd "$(dirname "$0")"
INFRA="$(pwd)"
ROOT="$(git rev-parse --show-toplevel)"

CI_BACKEND="${BACKEND_IMAGE:-}"
CI_FRONTEND="${FRONTEND_IMAGE:-}"

cd "$ROOT"
git sparse-checkout set infrastructure
git pull --ff-only origin master

cd "$INFRA"
if [ -n "$CI_BACKEND" ]; then
  export BACKEND_IMAGE="$CI_BACKEND"
fi
if [ -n "$CI_FRONTEND" ]; then
  export FRONTEND_IMAGE="$CI_FRONTEND"
fi

exec ./deploy-production.sh
