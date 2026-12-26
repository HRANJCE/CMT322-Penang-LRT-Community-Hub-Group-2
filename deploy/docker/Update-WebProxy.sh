#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# This script runs on the existing server as the SSH user.
# It only changes the web image and the web container in lrt-compose.
id=${1:-}
[[ "$id" =~ ^[a-f0-9]{32}$ ]] || { echo 'Invalid update ID.' >&2; exit 1; }
cd "$HOME/lrt-compose"

source_path=deploy/docker/nginx.conf
dockerfile=deploy/docker/Dockerfile.web
pending="$source_path.network-$id"
backup="$source_path.before-network-$id"
dockerfile_backup="$dockerfile.before-network-$id"
done_path="$source_path.network-$id.done"
backup_image="lrt-local/web:before-network-$id"
image=lrt-local/web:current

[[ -f compose.yaml && -f "$source_path" && -f "$dockerfile" && -s "$pending" && -f artifacts/web/index.html ]] || {
    echo 'Existing deployment or uploaded configuration missing. No changes made.' >&2
    exit 1
}

sudo -v
compose() { sudo docker compose -p lrt-compose -f compose.yaml "$@"; }

compose config --quiet
old_container=$(compose ps -q web)
[[ -n "$old_container" ]] || { echo 'Existing web container not running. Inspect deployment first.' >&2; exit 1; }
old_image=$(sudo docker inspect --format '{{.Image}}' "$old_container")
[[ -n "$old_image" ]] || { echo 'Cannot resolve existing web image.' >&2; exit 1; }
[[ "$(sudo docker inspect --format '{{.Config.Image}}' "$old_container")" == "$image" ]] || {
    echo 'Unexpected web image; refusing to update a different deployment.' >&2
    exit 1
}

cp -p -- "$source_path" "$backup"
cp -p -- "$dockerfile" "$dockerfile_backup"
sudo docker image tag "$old_image" "$backup_image"
recreate_attempted=0

rollback() {
    local result=$?
    trap - EXIT HUP INT TERM

    if (( result != 0 )); then
        set +e
        echo 'Web update failed. Restoring the previous configuration and image...' >&2
        cp -p -- "$backup" "$source_path"
        local restore_config=$?
        cp -p -- "$dockerfile_backup" "$dockerfile"
        local restore_dockerfile=$?
        sudo docker image tag "$backup_image" "$image"
        local restore_tag=$?

        if (( restore_config != 0 || restore_dockerfile != 0 || restore_tag != 0 )); then
            echo "Automatic restore incomplete. Backup: $backup / $dockerfile_backup / $backup_image" >&2
        elif (( recreate_attempted != 0 )); then
            if ! compose up -d --no-deps --no-build --force-recreate web; then
                echo "Automatic web restore failed. Backup: $backup / $dockerfile_backup / $backup_image" >&2
            fi
        fi
    fi

    rm -f -- "$pending"
    exit "$result"
}

trap rollback EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM

mv -- "$pending" "$source_path"

# Older server-side Dockerfiles may predate the static-file permission fix.
# Keep the original Dockerfile intact except for the missing permission step.
if ! grep -Fq 'RUN chmod -R a+rX /usr/share/nginx/html' "$dockerfile"; then
    printf '\nRUN chmod -R a+rX /usr/share/nginx/html\n' >> "$dockerfile"
fi

echo 'Building web image only...'
compose build web

echo 'Checking Nginx configuration in a temporary container (no published ports)...'
# Compose run defaults to interactive stdin even with -T. Do not let it
# consume a caller's script or input stream.
compose run --rm --no-deps -T --interactive=false web nginx -t </dev/null

echo 'Checking static page permissions as the Nginx worker user...'
compose run --rm --no-deps -T --interactive=false --user nginx --entrypoint sh web -c 'test -r /usr/share/nginx/html/index.html' </dev/null

recreate_attempted=1
compose up -d --no-deps --no-build web

echo 'Waiting for web health check...'
healthy=0
for attempt in $(seq 1 30); do
    container=$(compose ps -q web)
    if [[ -n "$container" ]] && [[ "$(sudo docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$container")" == healthy ]]; then
        healthy=1
        break
    fi
    sleep 4
done
(( healthy == 1 )) || { echo 'Web did not become healthy in time.' >&2; exit 1; }

# Use documentation-only IPs as Host/Origin strings, not network destinations.
# Neither address is added to the backend allowlist.
probe() {
    local host=$1 origin=$2 expected=$3 code

    code=$(curl -sS --max-time 8 -o /dev/null -w '%{http_code}' \
        -H "Host: $host" -H "Origin: $origin" \
        http://127.0.0.1:8080/api/lrt/events/public/list)

    [[ "$code" == "$expected" ]] || {
        echo "Proxy check failed: $host / $origin gave HTTP $code (expected $expected)." >&2
        return 1
    }
}

probe '198.51.100.77:8080' 'http://198.51.100.77:8080' 200
probe '192.0.2.88:8081' 'http://192.0.2.88:8081' 200
probe '198.51.100.77:8080' 'https://untrusted.invalid' 403
probe '198.51.100.77:8080' 'http://198.51.100.77:8081' 403

echo 'PASS: arbitrary same-origin ports work; unapproved cross-origin requests remain blocked.'
echo "Previous web configuration: $backup"
echo "Previous web Dockerfile: $dockerfile_backup"
echo "Previous web image: $backup_image"
compose ps
# The Windows caller checks this marker; exit 0 alone is insufficient.
touch "$done_path"
