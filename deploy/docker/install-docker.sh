#!/usr/bin/env bash
set -Eeuo pipefail
if (( EUID != 0 )); then exec sudo bash "$0" "$@"; fi
if command -v docker >/dev/null && docker compose version >/dev/null 2>&1; then
    docker info >/dev/null
    docker --version
    docker compose version
    echo "Docker and Compose already available; no installation performed."
    exit 0
fi
. /etc/os-release
[[ "$ID" == ubuntu && "$VERSION_ID" == 24.04 ]] || { echo "Expected Ubuntu 24.04; inspect OS first." >&2; exit 1; }
# Do not remove an existing Docker/Podman installation or packages belonging to another application.
for pkg in docker.io docker-doc docker-compose docker-compose-v2 podman-docker containerd runc; do
    if dpkg-query -W -f='${Status}' "$pkg" 2>/dev/null | grep -q 'install ok installed'; then
        echo "Existing package $pkg; stop and inspect compatibility before installing official Docker." >&2
        exit 1
    fi
done
apt-get update
apt-get install -y ca-certificates curl openssl unzip
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
chmod a+r /etc/apt/keyrings/docker.asc
cat >/etc/apt/sources.list.d/docker.sources <<SOURCES
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: ${UBUNTU_CODENAME:-$VERSION_CODENAME}
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
SOURCES
apt-get update
apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
systemctl enable --now docker
docker --version
docker compose version
docker info >/dev/null
