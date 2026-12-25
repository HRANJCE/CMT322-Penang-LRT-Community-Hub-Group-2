#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
cd "$(dirname "$0")/../.."
if (( EUID != 0 )); then exec sudo bash "$PWD/deploy/docker/prepare.sh" "$@"; fi
[[ -f compose.yaml && -f project322.sql && -s artifacts/backend.jar && -f artifacts/web/index.html ]] || { echo "Missing Compose config, SQL or locally built artifacts." >&2; exit 1; }
docker info >/dev/null
if [[ -f runtime/.initialized ]]; then
    for f in mysql-root-password spring.datasource.password spring.mail.password; do
        [[ -s "runtime/secrets/$f" ]] || { echo "Missing secret $f; inspect the existing deployment." >&2; exit 1; }
    done
    echo "Existing initialized runtime retained. Nothing rewritten."
    exit 0
fi
if [[ -e runtime ]]; then
    echo "Existing incomplete runtime directory; inspect it. No passwords or data overwritten." >&2
    exit 1
fi
if docker volume inspect lrt-compose-mysql-data >/dev/null 2>&1; then
    echo "Existing MySQL volume. Refusing to initialize over it." >&2
    exit 1
fi
if docker ps -aq --filter label=com.docker.compose.project=lrt-compose | grep -q .; then
    echo "Existing Compose project. Inspect before initializing." >&2
    exit 1
fi
if ss -H -lnt '( sport = :8080 )' | grep -q .; then
    echo "Server port 8080 is already in use; inspect before changing anything." >&2
    exit 1
fi
echo "Existing project322.sql includes stored accounts/data and DROP TABLE statements."
echo "The import will run only inside a NEW Docker MySQL volume. It cannot target host MySQL."
read -r -p "Type IMPORT to authorize the initial dump: " consent
[[ "$consent" == IMPORT ]] || { echo "Canceled."; exit 1; }
read -rs -p "Enter the current valid NetEase 163 SMTP app authorization code: " smtp
echo
[[ "$smtp" =~ ^[A-Za-z0-9]{8,128}$ ]] || { echo "Expected 163 app authorization code (letters/numbers)." >&2; exit 1; }
install -d -m 0700 runtime runtime/secrets
install -d -o 10001 -g 10001 -m 0750 runtime/state runtime/state/files
openssl rand -hex 24 | tr -d '\n' > runtime/secrets/mysql-root-password
openssl rand -hex 24 | tr -d '\n' > runtime/secrets/spring.datasource.password
printf '%s' "$smtp" > runtime/secrets/spring.mail.password
unset smtp
# A Compose file-backed secret is mounted into a container. The host parent is root-only,
# while these specific files are readable by the non-root application/container DB user.
chmod 0444 runtime/secrets/*
for source in files system/files; do
    if [[ -d "$source" ]]; then
        find "$source" -maxdepth 1 -type f -exec cp -n -- {} runtime/state/files/ \;
    fi
done
chown -R 10001:10001 runtime/state
find runtime/state -type d -exec chmod 0750 {} +
find runtime/state -type f -exec chmod 0640 {} +
touch runtime/.initialized
echo "Prepared persistent storage and private secrets. Next run: sudo docker compose --parallel 1 up -d --build"
