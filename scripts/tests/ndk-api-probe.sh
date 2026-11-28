#!/usr/bin/env bash
# Verifies the NDK facts the API 26 Radare2 build depends on:
#   - the NDK is r26d (26.3.x);
#   - posix_spawn family is undeclared when compiling for API 26;
#   - the same code compiles for API 28.
# Usage: ANDROID_NDK_HOME=/path/to/ndk-r26d bash scripts/tests/ndk-api-probe.sh
set -euo pipefail

: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to the NDK r26d directory}"

rev=$(sed -n 's/^Pkg.Revision = //p' "$ANDROID_NDK_HOME/source.properties")
case "$rev" in
    26.3.*) echo "NDK revision: $rev" ;;
    *) echo "expected NDK r26d (26.3.x), found '${rev:-unknown}'" >&2; exit 1 ;;
esac

bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

cat > "$work/probe.c" <<'C'
#include <spawn.h>
int probe(posix_spawn_file_actions_t *actions) {
    return posix_spawn_file_actions_adddup2(actions, 0, 1);
}
C

compile() {
    "$bin/aarch64-linux-android$1-clang" -c -Werror=implicit-function-declaration \
        -o "$work/probe-$1.o" "$work/probe.c" 2> "$work/err-$1.txt"
}

# API 26 must fail, and the failure must be about the posix_spawn family.
if compile 26; then
    echo "FAIL: posix_spawn compiled for API 26; the r2r exclusion assumption no longer holds" >&2
    exit 1
fi
if ! grep -q 'posix_spawn' "$work/err-26.txt"; then
    echo "FAIL: API 26 compile failed, but not on posix_spawn:" >&2
    cat "$work/err-26.txt" >&2
    exit 1
fi
echo "PASS: API 26 rejects posix_spawn (undeclared, as expected)"

# API 28 must compile the same code.
if ! compile 28; then
    echo "FAIL: posix_spawn does not compile for API 28:" >&2
    cat "$work/err-28.txt" >&2
    exit 1
fi
echo "PASS: API 28 declares posix_spawn"
