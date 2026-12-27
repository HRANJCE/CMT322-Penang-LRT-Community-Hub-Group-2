#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

# An isolated TLS gateway; the existing LRT Compose project is not modified.
IP=8.134.212.9
TARGET="$HOME/lrt-https"
APP="$HOME/lrt-compose"
NETWORK=lrt-compose_application
IMAGE=m.daocloud.io/docker.io/library/caddy:2.11.2-alpine
fail() { echo "$*" >&2; exit 1; }
for tool in curl python3 flock ss; do
    command -v "$tool" >/dev/null || fail "Missing command: $tool"
done
sudo -v
[[ -f "$APP/compose.yaml" ]] || fail 'Existing LRT deployment not found.'
app() { sudo docker compose -p lrt-compose -f "$APP/compose.yaml" "$@"; }
for service in web backend db; do
    id=$(app ps -q "$service")
    [[ -n "$id" && "$(sudo docker inspect --format '{{.State.Health.Status}}' "$id")" == healthy ]] ||
        fail "LRT $service is not healthy. Existing deployment was not changed."
done
sudo docker network inspect "$NETWORK" >/dev/null || fail 'LRT application network not found.'
curl -fsS --max-time 8 http://127.0.0.1/api/lrt/events/public/list |
    python3 -c 'import json,sys; sys.exit(0 if str(json.load(sys.stdin).get("code"))=="200" else 1)' ||
    fail 'Existing HTTP API is unavailable.'
mkdir -p "$TARGET"
[[ ! -L "$TARGET" ]] || fail 'HTTPS directory must not be a symlink.'
exec 9>"$TARGET/.enable.lock"
flock -n 9 || fail 'Another HTTPS setup is running.'
gateway() { sudo docker compose -p lrt-https -f "$TARGET/compose.yaml" "$@"; }

tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
cat > "$tmp/Caddyfile" <<'CADDY'
{
    admin off
    auto_https disable_redirects
    default_sni 8.134.212.9
}

(backend_proxy) {
    reverse_proxy backend:9095 {
        header_up X-Forwarded-Proto https
        header_up X-Forwarded-Port 443
        header_up -Forwarded
    }
}

https://8.134.212.9 {
    tls {
        issuer acme {
            dir https://acme-v02.api.letsencrypt.org/directory
            profile shortlived
            disable_http_challenge
        }
    }

    header Permissions-Policy "camera=(self), microphone=()"
    request_body {
        max_size 31457280
    }

    # Preserve the existing Nginx API prefix and file route semantics.
    # Proxy backend calls directly so HTTP Nginx cannot overwrite HTTPS
    # forwarded headers and break Spring's same-origin checks.
    handle_path /api/* {
        import backend_proxy
    }

    handle /files/* {
        import backend_proxy
    }

    handle {
        reverse_proxy web:80
    }
}
CADDY
cat > "$tmp/compose.yaml" <<'YAML'
name: lrt-https
services:
  https:
    image: m.daocloud.io/docker.io/library/caddy:2.11.2-alpine
    restart: unless-stopped
    mem_limit: 128m
    memswap_limit: 128m
    cpus: 0.25
    environment:
      GOMEMLIMIT: 90MiB
    ports:
      - "0.0.0.0:443:443"
    volumes:
      - ./Caddyfile:/etc/caddy/Caddyfile:ro
      - certificate-data:/data
      - certificate-config:/config
    networks:
      - lrt
    logging:
      driver: json-file
      options:
        max-size: "5m"
        max-file: "3"
networks:
  lrt:
    external: true
    name: lrt-compose_application
volumes:
  certificate-data:
  certificate-config:
YAML

# Refuse to overwrite an existing, independently configured gateway.
for file in Caddyfile compose.yaml; do
    if [[ -e "$TARGET/$file" ]]; then
        [[ ! -L "$TARGET/$file" ]] && cmp -s "$tmp/$file" "$TARGET/$file" ||
            fail "Existing $TARGET/$file differs. Inspect it before retrying."
    fi
done

# A running instance of this exact project is the only permitted existing
# listener. Refuse port conflicts; never stop other services.
existing=$(sudo docker ps -q --filter label=com.docker.compose.project=lrt-https --filter label=com.docker.compose.service=https)
if [[ -n "$(sudo ss -H -lnt '( sport = :443 )')" && -z "$existing" ]]; then
    fail 'TCP 443 is already in use. Nothing was stopped.'
fi
if [[ -n "$existing" ]]; then
    [[ -f "$TARGET/compose.yaml" && -f "$TARGET/Caddyfile" ]] ||
        fail 'An existing HTTPS container was found without its matching configuration.'
    [[ "$(sudo docker inspect --format '{{.Config.Image}}' "$existing")" == "$IMAGE" ]] ||
        fail 'Existing HTTPS container uses a different image.'
fi
for file in Caddyfile compose.yaml; do
    [[ -e "$TARGET/$file" ]] || install -m 600 "$tmp/$file" "$TARGET/$file"
done
gateway config --quiet
if ! sudo docker image inspect "$IMAGE" >/dev/null 2>&1; then
    echo 'Downloading the HTTPS gateway (one-time operation)...'
    gateway pull https
fi
# Validate without publishing any ports.
gateway run --rm --no-deps https caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile </dev/null
echo 'Starting HTTPS on TCP 443. The existing HTTP service and database remain running.'
gateway up -d --no-deps --pull never https </dev/null

# Verify the trusted certificate, including IP SAN, without requiring NAT loopback.
# Never use --insecure or bypass certificate validation.
probe() {
    curl --noproxy '*' --connect-to "$IP:443:127.0.0.1:443" --connect-timeout 3 --max-time 6 "$@"
}
echo 'Waiting for Let’s Encrypt public IP certificate and HTTPS API...'
for ((i=1;i<=36;i++)); do
    if probe -fsS "https://$IP/" -o /dev/null 2>/dev/null &&
       probe -fsS -H "Origin: https://$IP" "https://$IP/api/lrt/events/public/list" 2>/dev/null |
       python3 -c 'import json,sys
try: sys.exit(0 if str(json.load(sys.stdin).get("code"))=="200" else 1)
except Exception: sys.exit(1)'; then
        code=$(probe -sS -o /dev/null -w '%{http_code}' -H 'Origin: https://untrusted.invalid'             "https://$IP/api/lrt/events/public/list") || fail 'HTTPS origin check failed.'
        [[ "$code" == 403 ]] || fail "Cross-origin verification failed (HTTP $code)."
        echo "PASS: public IP certificate is trusted and HTTPS API works."
        echo "Server URL: https://$IP"
        echo "Open this address on your phone and allow camera access when scanning."
        echo "The gateway renews its certificate automatically."
        exit 0
    fi
    sleep 5
done
gateway logs --tail=30 https
fail 'HTTPS is not ready. Check public TCP 443 reachability and ACME connectivity. The HTTP website is unchanged; the gateway will continue retrying.'
