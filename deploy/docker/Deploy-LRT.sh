#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# Update an initialized LRT deployment. Never initialize or recreate its database.
id=${1:-}
[[ "$id" =~ ^[a-f0-9]{32}$ ]] || { echo 'Invalid release ID.' >&2; exit 1; }
cd "$HOME/lrt-compose"
target=$PWD
archive="$target/.lrt-release-$id.tar.gz"
done_path="$target/.lrt-release-$id.done"

fail() { echo "$*" >&2; exit 1; }
compose() { sudo docker compose -p lrt-compose -f "$target/compose.yaml" "$@"; }

for tool in flock python3 curl ss; do
    command -v "$tool" >/dev/null || fail "Missing server command: $tool"
done

# One release at a time, including releases from other development PCs.
exec 9>"$target/.lrt-deploy.lock"
flock -n 9 || fail 'Another LRT release is already running.'
[[ -f compose.yaml && -f "$archive" ]] || fail 'Existing deployment or release archive missing.'
sudo -v
sudo test -f runtime/.initialized || fail 'LRT is not initialized. This is an update-only script.'
compose config --quiet

incoming=''
backup=''
backend_switched=0
web_switched=0
port_switched=0
backend_attempted=0
web_attempted=0
moved_paths=()
backend_image=lrt-local/backend:current
web_image=lrt-local/web:current
backend_candidate="lrt-local/backend:release-$id"
web_candidate="lrt-local/web:release-$id"
backend_previous="lrt-local/backend:before-release-$id"
web_previous="lrt-local/web:before-release-$id"

container_for() { compose ps -q "$1"; }
image_of() { sudo docker inspect --format '{{.Image}}' "$1"; }
health_of() { sudo docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$1"; }

published_address() {
    sudo docker inspect --format '{{json .HostConfig.PortBindings}}' "$1" |
        python3 -c 'import json,sys; p=json.load(sys.stdin)
if not isinstance(p,dict) or set(p) != {"80/tcp"} or len(p["80/tcp"] or []) != 1:
    sys.exit("Unexpected web port bindings.")
b=p["80/tcp"][0]
if b.get("HostPort") not in ("80","8080","22") or b.get("HostIp") not in ("127.0.0.1","0.0.0.0"):
    sys.exit("Unexpected web host address or port.")
print(b["HostIp"] + ":" + b["HostPort"])'
}

wait_healthy() {
    local service=$1 expected_image=$2 container status attempt
    echo "Waiting for $service health check..."

    for ((attempt=1; attempt<=45; attempt++)); do
        container=$(container_for "$service") || return 1
        if [[ -n "$container" ]]; then
            status=$(health_of "$container") || return 1

            if [[ "$status" == healthy && "$(image_of "$container")" == "$expected_image" ]]; then
                return 0
            fi
        fi
        sleep 4
    done

    echo "$service did not become healthy in time." >&2
    return 1
}

rollback() {
    local result=$? restore_failed=0 web_restore_failed=0 path i
    trap - EXIT HUP INT TERM

    if (( result != 0 )); then
        set +e

        if (( backend_switched || web_switched || port_switched || ${#moved_paths[@]} )); then
            echo 'Release failed. Restoring previous application files and images...' >&2

            for ((i=${#moved_paths[@]}-1; i>=0; i--)); do
                path=${moved_paths[i]}
                if [[ -e "$target/$path" ]]; then
                    mkdir -p "$backup/failed/$(dirname "$path")" &&
                        mv -T -- "$target/$path" "$backup/failed/$path" || { restore_failed=1; continue; }
                fi
                mv -T -- "$backup/source/$path" "$target/$path" || restore_failed=1
            done

            if (( backend_switched )); then
                if sudo docker image tag "$backend_previous" "$backend_image"; then
                    if (( backend_attempted )); then
                        compose up -d --no-deps --no-build --pull never --force-recreate backend </dev/null &&
                            wait_healthy backend "$old_backend_image" || restore_failed=1
                    fi
                else
                    restore_failed=1
                fi
            fi

            if (( port_switched )); then
                cp -p -- "$backup/source/compose.yaml" "$target/compose.yaml" || web_restore_failed=1
            fi

            if (( web_switched )); then
                sudo docker image tag "$web_previous" "$web_image" || web_restore_failed=1
            fi

            if (( web_attempted && !web_restore_failed )); then
                compose up -d --no-deps --no-build --pull never --force-recreate web </dev/null &&
                    wait_healthy web "$old_web_image" &&
                    [[ "$(published_address "$(container_for web)")" == "$old_web_address" ]] || web_restore_failed=1
            fi

            if (( web_restore_failed )); then restore_failed=1; fi

            if (( backend_attempted && !web_attempted )); then
                wait_healthy web "$old_web_image" || restore_failed=1
            fi

            if (( restore_failed )); then
                echo 'Automatic application rollback incomplete. Inspect the retained backups.' >&2
            else
                echo 'Previous application version restored. No database restore was performed.' >&2
            fi
        else
            echo 'Release stopped before switching the running application.' >&2
        fi

        if [[ -n "$backup" ]]; then echo "Backup directory: $backup" >&2; fi
        rm -f -- "$done_path"
    fi

    if [[ -n "$incoming" ]]; then rm -rf -- "$incoming"; fi
    exit "$result"
}

trap rollback EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM

# Require a known healthy deployment before making changes.
old_backend=$(container_for backend)
old_web=$(container_for web)
old_db=$(container_for db)
[[ -n "$old_backend" && -n "$old_web" && -n "$old_db" ]] || fail 'Expected three running LRT containers.'
for container in "$old_backend" "$old_web" "$old_db"; do
    [[ "$(health_of "$container")" == healthy ]] || fail 'An existing LRT container is not healthy.'
done
[[ "$(sudo docker inspect --format '{{.Config.Image}}' "$old_backend")" == "$backend_image" ]] || fail 'Unexpected backend image.'
[[ "$(sudo docker inspect --format '{{.Config.Image}}' "$old_web")" == "$web_image" ]] || fail 'Unexpected web image.'

old_backend_image=$(image_of "$old_backend")
old_web_image=$(image_of "$old_web")
old_web_address=$(published_address "$old_web")
old_db_started=$(sudo docker inspect --format '{{.State.StartedAt}}' "$old_db")

if (( $(df -Pk "$target" | awk 'NR==2 {print $4}') < 2097152 )); then
    fail 'Less than 2 GiB of free disk space. Inspect available storage before updating.'
fi

incoming=$(mktemp -d "$HOME/.lrt-release-incoming.XXXXXXXX")

# Reject unexpected paths and links before extracting a release.
python3 - "$archive" "$incoming" <<'PY'
import pathlib
import sys
import tarfile

allowed = {
    "compose.yaml", ".dockerignore", "artifacts", "artifacts/backend.jar",
    "artifacts/web", "deploy", "deploy/docker",
    "deploy/docker/application-container.yml", "deploy/docker/Dockerfile.backend",
    "deploy/docker/Dockerfile.web", "deploy/docker/nginx.conf",
}

with tarfile.open(sys.argv[1], "r:gz") as archive:
    members = archive.getmembers()

    for member in members:
        path = pathlib.PurePosixPath(member.name)

        if path.is_absolute() or ".." in path.parts or not (member.isfile() or member.isdir()):
            raise SystemExit("Unsafe release archive entry.")

        if str(path) != "." and str(path) not in allowed and not str(path).startswith("artifacts/web/"):
            raise SystemExit("Unexpected release archive entry.")

    archive.extractall(sys.argv[2], members=members, filter="data")
PY

required=(
    compose.yaml .dockerignore artifacts/backend.jar artifacts/web/index.html
    deploy/docker/application-container.yml deploy/docker/Dockerfile.backend
    deploy/docker/Dockerfile.web deploy/docker/nginx.conf
)

for path in "${required[@]}"; do
    [[ -s "$incoming/$path" && -s "$target/$path" ]] || fail "Missing required release file: $path"
done

# Migrate only the existing web service's published port. Preserve host-specific
# settings (database, secrets, limits, networks and backend origin allowlist).
configured_address=$(python3 - "$target/compose.yaml" "$incoming/compose.yaml" "$incoming/.published-compose.yaml" <<'PYTHON'
import pathlib
import re
import sys

live, release, output = map(pathlib.Path, sys.argv[1:])
pattern = re.compile(rb'(?m)^([ \t]*-[ \t]*["\']?)(127\.0\.0\.1|0\.0\.0\.0):(8080|80|22)(:80["\']?[ \t]*\r?)$')

def mapping(path):
    data = path.read_bytes()
    matches = list(pattern.finditer(data))
    if len(matches) != 1:
        raise SystemExit("Expected one recognized LRT web port mapping; refusing to rewrite Compose.")
    return data, matches[0]

old, old_match = mapping(live)
_, new_match = mapping(release)
if new_match.group(2) != b"0.0.0.0" or new_match.group(3) != b"80":
    raise SystemExit("Release Compose must explicitly publish TCP 80.")
start, end = old_match.start(2), old_match.end(3)
output.write_bytes(old[:start] + b"0.0.0.0:80" + old[end:])
print((old_match.group(2) + b":" + old_match.group(3)).decode("ascii"))
PYTHON
)

[[ "$configured_address" == "$old_web_address" ]] ||
    fail 'Live LRT web port differs from its Compose file; inspect before updating.'

port_changed=0
if [[ "$configured_address" != 0.0.0.0:80 ]]; then
    if [[ "$configured_address" != *:80 ]]; then
        listeners=$(sudo ss -H -lnt '( sport = :80 )')
        [[ -z "$listeners" ]] || fail 'Server TCP 80 is already in use. No containers were changed.'
    fi

    port_changed=1
    echo 'Web port 80 will be published on the server network interfaces.'
fi

if ! cmp -s "$target/compose.yaml" "$incoming/compose.yaml"; then
    echo 'NOTICE: All other live Compose settings will be preserved.'
fi

# Maven can change ZIP timestamps without changing the actual JAR content.
jar_equal() {
    python3 - "$1" "$2" <<'PY'
import hashlib
import sys
import zipfile

def fingerprint(path):
    with zipfile.ZipFile(path) as archive:
        names = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
        if len(names) != len(set(names)):
            raise ValueError("Duplicate JAR entries")

        result = {}

        for name in names:
            digest = hashlib.sha256()
            with archive.open(name) as entry:
                for block in iter(lambda: entry.read(1024 * 1024), b""):
                    digest.update(block)
            result[name] = digest.digest()

        return result

sys.exit(0 if fingerprint(sys.argv[1]) == fingerprint(sys.argv[2]) else 1)
PY
}

backend_changed=0
web_changed=0
ignore_changed=0

if ! jar_equal "$target/artifacts/backend.jar" "$incoming/artifacts/backend.jar" ||
    ! cmp -s deploy/docker/Dockerfile.backend "$incoming/deploy/docker/Dockerfile.backend" ||
    ! cmp -s deploy/docker/application-container.yml "$incoming/deploy/docker/application-container.yml"; then
    backend_changed=1
fi

if ! diff -qr artifacts/web "$incoming/artifacts/web" >/dev/null ||
    ! cmp -s deploy/docker/Dockerfile.web "$incoming/deploy/docker/Dockerfile.web" ||
    ! cmp -s deploy/docker/nginx.conf "$incoming/deploy/docker/nginx.conf"; then
    web_changed=1
fi

# A previous upload-only run may have changed the staged artifacts without
# rebuilding the running containers. Do not treat that situation as a no-op.
if (( !backend_changed )); then
    live_jar=$(sudo docker exec "$old_backend" sha256sum /app/backend.jar)
    staged_jar=$(sha256sum artifacts/backend.jar)

    if [[ "${live_jar%% *}" != "${staged_jar%% *}" ]]; then
        backend_changed=1
    fi
fi

if (( !web_changed )); then
    live_nginx=$(sudo docker exec "$old_web" sha256sum /etc/nginx/conf.d/default.conf)
    staged_nginx=$(sha256sum deploy/docker/nginx.conf)

    if [[ "${live_nginx%% *}" != "${staged_nginx%% *}" ]]; then
        web_changed=1
    else
        # The base Nginx image may contain a default 50x.html page.
        (cd artifacts/web && find . -type f -exec sha256sum {} + | LC_ALL=C sort) > "$incoming/.expected-web"
        sudo docker exec "$old_web" sh -c 'cd /usr/share/nginx/html && find . -type f -exec sha256sum {} +' |
            LC_ALL=C sort > "$incoming/.live-web"

        if [[ -n "$(LC_ALL=C comm -23 "$incoming/.expected-web" "$incoming/.live-web")" ]]; then
            web_changed=1
        fi

        rm -f -- "$incoming/.expected-web" "$incoming/.live-web"
    fi
fi

if ! cmp -s .dockerignore "$incoming/.dockerignore"; then
    ignore_changed=1
    backend_changed=1
    web_changed=1
fi

probe() {
    local host=$1 origin=$2 expected=$3 code
    code=$(curl -sS --max-time 8 -o /dev/null -w '%{http_code}' \
        -H "Host: $host" -H "Origin: $origin" \
        http://127.0.0.1/api/lrt/events/public/list)

    [[ "$code" == "$expected" ]] || {
        echo "Proxy check failed: $host / $origin gave HTTP $code (expected $expected)." >&2
        return 1
    }
}

check_release() {
    local expected_backend=$1 expected_web=$2

    wait_healthy backend "$expected_backend"
    wait_healthy web "$expected_web"
    [[ "$(container_for db)" == "$old_db" ]] || fail 'Unexpected database container change.'
    [[ "$(sudo docker inspect --format '{{.State.StartedAt}}' "$old_db")" == "$old_db_started" ]] ||
        fail 'Unexpected database restart.'
    [[ "$(health_of "$old_db")" == healthy ]] || fail 'Database is not healthy.'
    [[ "$(published_address "$(container_for web)")" == 0.0.0.0:80 ]] ||
        fail 'LRT web port is not published on the server network interfaces.'

    curl -fsS --max-time 8 http://127.0.0.1/ >/dev/null
    curl -fsS --max-time 8 http://127.0.0.1/api/lrt/events/public/list |
        python3 -c 'import json,sys; sys.exit(0 if str(json.load(sys.stdin).get("code")) == "200" else 1)'

    # Simulate the public browser origin without depending on public hairpin NAT.
    probe '8.134.212.9' 'http://8.134.212.9' 200
    probe '198.51.100.77' 'http://198.51.100.77' 200
    probe '8.134.212.9' 'https://untrusted.invalid' 403
    probe '8.134.212.9' 'http://8.134.212.9:8081' 403
}

if (( !backend_changed && !web_changed && !port_changed )); then
    echo 'No application changes detected. No containers restarted.'
    check_release "$old_backend_image" "$old_web_image"
    compose ps
    touch "$done_path"
    exit 0
fi

backup=$(mktemp -d "$HOME/lrt-compose-release-backup-$id.XXXXXXXX")
mkdir -p "$backup/source"
echo "Backup directory: $backup"
echo 'Backing up the existing LRT database (read-only export)...'

compose exec -T db sh -c 'MYSQL_PWD="$(cat /run/secrets/mysql-root-password)" mysqldump -uroot --single-transaction --no-tablespaces --set-gtid-purged=OFF --routines --events --databases project322' \
    </dev/null > "$backup/database.sql.tmp"
[[ -s "$backup/database.sql.tmp" ]] || fail 'Database backup is empty.'
mv -- "$backup/database.sql.tmp" "$backup/database.sql"

expected_backend=$old_backend_image
expected_web=$old_web_image

# Build both candidates before changing any running container.
# Their context contains compiled artifacts only, not host runtime data.
# Use the already working Compose builder, including hosts without Buildx.
# This build-only configuration does not declare a database or create containers.
cat > "$incoming/.candidate-compose.yaml" <<YAML
services:
  backend:
    image: $backend_candidate
    build:
      context: .
      dockerfile: deploy/docker/Dockerfile.backend
  web:
    image: $web_candidate
    build:
      context: .
      dockerfile: deploy/docker/Dockerfile.web
YAML

build_candidate() {
    sudo docker compose -p "lrt-release-$id" -f "$incoming/.candidate-compose.yaml" \
        --parallel 1 build "$1" </dev/null
}

if (( backend_changed )); then
    sudo docker image tag "$old_backend_image" "$backend_previous"
    echo 'Building backend image...'
    build_candidate backend
    expected_backend=$(sudo docker image inspect --format '{{.Id}}' "$backend_candidate")
fi

if (( web_changed )); then
    sudo docker image tag "$old_web_image" "$web_previous"
    echo 'Building web image...'
    build_candidate web
    expected_web=$(sudo docker image inspect --format '{{.Id}}' "$web_candidate")

    echo 'Checking candidate web image...'
    sudo docker run --rm --network lrt-compose_application --memory 96m --cpus 0.15 \
        "$web_candidate" nginx -t </dev/null
    sudo docker run --rm --network none --memory 96m --cpus 0.15 --user nginx --entrypoint sh \
        "$web_candidate" -c 'test -r /usr/share/nginx/html/index.html' </dev/null
fi

if (( backend_changed )); then
    backend_switched=1
    sudo docker image tag "$backend_candidate" "$backend_image"
    backend_attempted=1
    compose up -d --no-deps --no-build --pull never backend </dev/null
    wait_healthy backend "$expected_backend"
fi

if (( port_changed )); then
    cp -p -- "$target/compose.yaml" "$backup/source/compose.yaml"
    port_switched=1
    mv -T -- "$incoming/.published-compose.yaml" "$target/compose.yaml"
    compose config --quiet
fi

if (( web_changed )); then
    web_switched=1
    sudo docker image tag "$web_candidate" "$web_image"
fi

if (( web_changed || port_changed )); then
    web_attempted=1
    compose up -d --no-deps --no-build --pull never --force-recreate web </dev/null
fi

echo 'Checking website, API and network access...'
check_release "$expected_backend" "$expected_web"

# Commit only verified application inputs. Runtime and SQL remain untouched.
commit_path() {
    local path=$1
    mkdir -p "$backup/source/$(dirname "$path")"
    mv -T -- "$target/$path" "$backup/source/$path"
    moved_paths+=("$path")
    mv -T -- "$incoming/$path" "$target/$path"
}

if (( backend_changed )); then
    commit_path artifacts/backend.jar
    commit_path deploy/docker/Dockerfile.backend
    commit_path deploy/docker/application-container.yml
fi

if (( web_changed )); then
    commit_path artifacts/web
    commit_path deploy/docker/Dockerfile.web
    commit_path deploy/docker/nginx.conf
fi

if (( ignore_changed )); then commit_path .dockerignore; fi

compose ps
echo 'PASS: LRT application healthy; server TCP 80 published; database container unchanged.'
echo "Previous release and database export: $backup"
touch "$done_path"
