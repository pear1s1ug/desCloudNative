#!/usr/bin/env bash
# Imprime un access token del emisor local. Uso: ./token.sh admin|cliente
set -euo pipefail
ROL="${1:-admin}"
curl -s -X POST http://localhost:8095/nexus/token \
  -d grant_type=client_credentials -d "client_id=nexus-${ROL}" -d client_secret=local \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])'
