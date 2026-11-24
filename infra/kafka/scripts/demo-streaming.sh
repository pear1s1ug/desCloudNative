#!/usr/bin/env bash
# =====================================================================
#  Genera tráfico de negocio para la demo de streaming (Nexus Gaming).
#  Llama al BFF (o al API Gateway) con tokens reales, igual que el frontend.
#
#  Uso: API=http://localhost:8081 TOKEN_ADMIN=... TOKEN_CLIENTE=... ./demo-streaming.sh [ventas|quiebre|alto-monto|falla|todo]
#  Sin TOKEN_* usa el emisor local de infra/dev-idp.
# =====================================================================
set -euo pipefail
API="${API:-http://localhost:8081}"
DIR="$(cd "$(dirname "$0")/../../dev-idp" && pwd)"
TA="${TOKEN_ADMIN:-$("$DIR/token.sh" admin)}"
TC="${TOKEN_CLIENTE:-$("$DIR/token.sh" cliente)}"

comprar() { # productoId cantidad
  curl -s -X POST "$API/api/ordenes" -H "Authorization: Bearer $TC" -H "Content-Type: application/json" \
    -d "{\"items\":[{\"productoId\":$1,\"cantidad\":$2}]}"; echo
}
producto_id() { # nombre exacto
  curl -s "$API/api/productos" -H "Authorization: Bearer $TA" \
    | python3 -c "import json,sys; print(next(p['id'] for p in json.load(sys.stdin) if p['nombre']==sys.argv[1]))" "$1"
}

ventas() {
  echo "== Compras variadas"
  curl -s "$API/api/usuarios/me" -H "Authorization: Bearer $TC" >/dev/null
  for par in "2 1" "4 1" "9 3" "3 1" "1 2" "6 1" "2 2" "7 1"; do comprar $par; sleep 1; done
}
quiebre() {
  echo "== Se agota la webcam (stock 3): alerta de quiebre y solicitud de reposición"
  comprar "$(producto_id 'Webcam Full HD 60 fps')" 3
}
alto_monto() {
  echo "== Compra de alto monto (> \$500.000): alerta comercial"
  comprar "$(producto_id 'Tarjeta gráfica RTX 5070 12 GB')" 1
}
falla() {
  echo "== Producto con '#falla': la analítica falla, reintenta 3 veces y envía el evento al DLT"
  curl -s -X POST "$API/api/productos" -H "Authorization: Bearer $TA" -H "Content-Type: application/json" \
    -d '{"nombre":"Mouse #falla","descripcion":"Prueba de errores","precio":9990,"stock":10,"categoria":"Periféricos"}'; echo
}

case "${1:-todo}" in
  ventas) ventas ;;
  quiebre) quiebre ;;
  alto-monto) alto_monto ;;
  falla) falla ;;
  todo) ventas; quiebre; alto_monto ;;
  *) echo "Uso: $0 [ventas|quiebre|alto-monto|falla|todo]"; exit 1 ;;
esac
