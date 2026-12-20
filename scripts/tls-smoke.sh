#!/usr/bin/env bash
# Smoke test for the optional "tls" compose profile (Caddy in front of nginx and the backend).
#
#   docker compose --profile tls up -d --build --wait
#   ./scripts/tls-smoke.sh https://localhost
#
# With DOMAIN=localhost Caddy signs with its own internal CA, which curl does not trust, hence -k
# (the certificate chain itself is not what is under test here).
set -euo pipefail

BASE="${1:-https://localhost}"
HTTP_BASE="${BASE/https:/http:}"
failures=0

fail() { echo "FAIL: $*" >&2; failures=$((failures + 1)); }
pass() { echo "ok:   $*"; }

# Caddy has no healthcheck, and it may still be issuing the certificate: wait for the first answer.
echo "Waiting for $BASE ..."
for attempt in $(seq 1 60); do
  if curl -ksS -o /dev/null --max-time 5 "$BASE/"; then break; fi
  [ "$attempt" -eq 60 ] && { echo "FAIL: $BASE never answered" >&2; exit 1; }
  sleep 2
done

status() { curl -ks -o /dev/null -w '%{http_code}' --max-time 10 "$@"; }

# 1. The SPA is served over HTTPS (through Caddy -> nginx).
body="$(curl -ks --max-time 10 "$BASE/")"
[ "$(status "$BASE/")" = "200" ] && grep -q 'id="root"' <<<"$body" \
  && pass "HTTPS serves the SPA" || fail "HTTPS does not serve the SPA"

# 2. Client-side routes fall back to index.html (nginx try_files, reached through Caddy).
[ "$(status "$BASE/transactions")" = "200" ] \
  && pass "SPA route falls back to index.html" || fail "SPA route /transactions is not served"

# 3. HSTS is sent by the TLS terminator, and nginx's security headers survive the proxy hop.
headers="$(curl -ksI --max-time 10 "$BASE/")"
grep -qi '^strict-transport-security: max-age=' <<<"$headers" \
  && pass "Strict-Transport-Security is sent" || fail "Strict-Transport-Security is missing"
grep -qi '^content-security-policy:' <<<"$headers" \
  && pass "Content-Security-Policy reaches the browser" || fail "Content-Security-Policy is missing"
grep -qi '^server: caddy' <<<"$headers" \
  && fail "Server header leaks the proxy name" || pass "Server header is not exposed"

# 4. The API is routed to the backend, and only the health endpoint of the actuator is public.
health="$(curl -ks --max-time 10 "$BASE/api/actuator/health")"
grep -q '"status":"UP"' <<<"$health" \
  && pass "/api/actuator/health is reachable and UP" || fail "/api/actuator/health is not UP: $health"
[ "$(status "$BASE/api/actuator/prometheus")" = "404" ] \
  && pass "/api/actuator/prometheus is hidden (404)" || fail "/api/actuator/prometheus is reachable from outside"

# 5. Plain HTTP is redirected to HTTPS.
code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 10 "$HTTP_BASE/")"
location="$(curl -sI --max-time 10 "$HTTP_BASE/" | tr -d '\r' | awk -F': ' 'tolower($1)=="location"{print $2}')"
if [[ "$code" =~ ^30[1278]$ ]] && [[ "$location" == https://* ]]; then
  pass "HTTP redirects to HTTPS ($code)"
else
  fail "HTTP is not redirected to HTTPS (status $code, location '$location')"
fi

if [ "$failures" -gt 0 ]; then
  echo "$failures check(s) failed" >&2
  exit 1
fi
echo "TLS profile smoke test passed"
