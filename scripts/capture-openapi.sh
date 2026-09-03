#!/usr/bin/env bash
#
#  Writes openapi.json from a running application, so the frontend's API types are generated from
#  the contract rather than typed out by hand (docs/24 §24.3).
#
#  Usage:  ./scripts/capture-openapi.sh [base-url]     default http://127.0.0.1:8080
#
#  Run it whenever an endpoint or a response shape changes; `npm --prefix frontend run api:types`
#  then turns the result into TypeScript. Checking the schema in means the frontend builds without
#  a database, and a contract change shows up as a diff in a review rather than as a runtime
#  surprise.
#
set -euo pipefail
cd "$(dirname "$0")/.."

BASE_URL="${1:-http://127.0.0.1:8080}"
OUTPUT="openapi.json"
RAW="$(mktemp)"
trap 'rm -f "$RAW"' EXIT

echo "Reading ${BASE_URL}/v3/api-docs"
curl -fsS --noproxy '*' "${BASE_URL}/v3/api-docs" -o "$RAW"

python3 - "$RAW" "$OUTPUT" <<'PY'
import json, re, sys

with open(sys.argv[1], encoding="utf-8") as file:
    document = json.load(file)

# springdoc substitutes the API version into the path template as the version string the controller
# declares — "1" — producing `/api/1/...`. Both that and `/api/v1/...` reach the same handler,
# because Spring's version parser ignores a leading "v". They are NOT interchangeable for the
# client: the refresh token cookie is issued with `Path=/api/v1/auth` (RefreshTokenCookies), and a
# browser attaches a cookie only to paths under its own. A frontend built on `/api/1/...` would log
# in successfully and then be unable to refresh, which looks like a session that expires after
# fifteen minutes for no reason.
#
# So the canonical form — the one in every document and every test — is what gets written here.
document["paths"] = {
    re.sub(r"^/api/(\d+)/", r"/api/v\1/", path): operations
    for path, operations in document["paths"].items()
}

with open(sys.argv[2], "w", encoding="utf-8") as file:
    json.dump(document, file, indent=2, ensure_ascii=False, sort_keys=True)
    file.write("\n")

schemas = len(document.get("components", {}).get("schemas", {}))
print(f"{len(document['paths'])} paths, {schemas} schemas")
PY

echo "Wrote ${OUTPUT}"
