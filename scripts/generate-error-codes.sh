#!/usr/bin/env bash
#
#  Writes the frontend's error-code union from the Java enum that defines it.
#
#  docs/24 §24.8: the client branches on machine codes and never on message text. That only works
#  if the client knows every code, and a hand-kept list of a hundred and ten constants drifts the
#  first week. So it is generated from `ErrorCode.java`, which is the single source of truth, and
#  a code deleted on the server becomes a TypeScript error on the client rather than a branch that
#  can never be taken.
#
#  Run it after changing ErrorCode; `npm --prefix frontend run api:types` does it for you.
#
set -euo pipefail
cd "$(dirname "$0")/.."

SOURCE="src/main/java/com/fitness/shared/error/ErrorCode.java"
OUTPUT="frontend/src/shared/api/error-codes.ts"

python3 - "$SOURCE" "$OUTPUT" <<'PY'
import re, sys

source = open(sys.argv[1], encoding="utf-8").read()
body = source[source.index("{") + 1 : source.rindex("}")]
# Enum constants only: a bare identifier at the start of a line, before any method the enum grows.
codes = re.findall(r"^\s{4}([A-Z][A-Z0-9_]*)\s*(?:,|;|$)", body, re.M)
if not codes:
    raise SystemExit(f"No enum constants found in {sys.argv[1]}")

lines = [
    "/**",
    " * Every error code the server can answer with.",
    " *",
    " * GENERATED from `src/main/java/com/fitness/shared/error/ErrorCode.java` by",
    " * `scripts/generate-error-codes.sh`. Do not edit: the server owns this list.",
    " *",
    " * docs/24 §24.8 — branch on the code, never on the message. The message is written for a",
    " * person and will be rewritten; the code is the contract.",
    " */",
    "",
    "export const ERROR_CODES = [",
]
lines += [f"  '{code}'," for code in codes]
lines += [
    "] as const;",
    "",
    "export type ErrorCode = (typeof ERROR_CODES)[number];",
    "",
    "const KNOWN = new Set<string>(ERROR_CODES);",
    "",
    "export function isErrorCode(value: unknown): value is ErrorCode {",
    "  return typeof value === 'string' && KNOWN.has(value);",
    "}",
    "",
]

open(sys.argv[2], "w", encoding="utf-8").write("\n".join(lines))
print(f"{len(codes)} error codes -> {sys.argv[2]}")
PY
