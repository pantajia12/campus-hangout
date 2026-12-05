#!/usr/bin/env bash
# Runs on the VM: creates .env once (random secrets that never leave the server), then (re)starts the stack.
# Usage: bash deploy.sh <domain> [auto-approve true|false]
set -euo pipefail
cd "$(dirname "$0")"

DOMAIN="${1:?usage: deploy.sh <domain> [true|false]}"
AUTO_APPROVE="${2:-true}"

if [ ! -f .env ]; then
  umask 077
  {
    echo "DOMAIN=$DOMAIN"
    echo "POSTGRES_PASSWORD=$(openssl rand -hex 24)"
    echo "JWT_SECRET=$(openssl rand -hex 48)"
    echo "STUDENT_VERIFICATION_AUTO_APPROVE=$AUTO_APPROVE"
  } > .env
  echo "Created .env with new secrets."
fi
# Keep the domain and approval mode in sync with what was asked for this time.
sed -i "s/^DOMAIN=.*/DOMAIN=$DOMAIN/" .env
if grep -q '^STUDENT_VERIFICATION_AUTO_APPROVE=' .env; then
  sed -i "s/^STUDENT_VERIFICATION_AUTO_APPROVE=.*/STUDENT_VERIFICATION_AUTO_APPROVE=$AUTO_APPROVE/" .env
else
  echo "STUDENT_VERIFICATION_AUTO_APPROVE=$AUTO_APPROVE" >> .env
fi

sudo docker compose up -d --build --remove-orphans

echo "Waiting for the server to start (Flyway migrations run on the first start)..."
for _ in $(seq 1 60); do
  if curl -fsS http://127.0.0.1:8080/api/v1/ping > /dev/null 2>&1; then
    echo "SERVER_UP"
    sudo docker compose ps
    exit 0
  fi
  sleep 5
done
echo "The server did not start. Last log lines:"
sudo docker compose logs --tail 80 server
exit 1
