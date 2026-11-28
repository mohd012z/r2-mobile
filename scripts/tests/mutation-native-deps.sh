#!/usr/bin/env bash
# Mutation checks for scripts/lib/native-deps.sh: each mutant must be caught by
# scripts/tests/test-native-deps.sh. A mutant the suite still passes means a missing test.
set -uo pipefail

HERE="$(cd "$(dirname "$0")/../.." && pwd)"
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT

fails=0

# mutate NAME SED_EXPRESSION EXPECTED_FAILING_TEST_SUBSTRING
mutate() {
    local name=$1 expr=$2 expect=$3 dir="$T/$1"
    mkdir -p "$dir/scripts/lib" "$dir/scripts/tests"
    cp "$HERE/scripts/lib/native-deps.sh" "$dir/scripts/lib/"
    cp "$HERE/scripts/tests/test-native-deps.sh" "$dir/scripts/tests/"
    sed -i "$expr" "$dir/scripts/lib/native-deps.sh"
    if cmp -s "$HERE/scripts/lib/native-deps.sh" "$dir/scripts/lib/native-deps.sh"; then
        echo "FAIL: mutant '$name' did not change the library (bad sed expression)"
        fails=$((fails + 1))
        return
    fi
    local out status
    out=$(bash "$dir/scripts/tests/test-native-deps.sh" 2>&1)
    status=$?
    if [ "$status" -eq 0 ]; then
        echo "FAIL: mutant '$name' survived; the suite missed it"
        fails=$((fails + 1))
    elif ! grep -q "FAIL: $expect" <<<"$out"; then
        echo "FAIL: mutant '$name' was caught, but not by '$expect'"
        fails=$((fails + 1))
    else
        echo "PASS: mutant '$name' caught by '$expect'"
    fi
}

# Mutant 1: origin verification removed.
mutate origin-check 's/\[ "\$origin" = "\$url" \]/true/' \
    "existing: origin URL mismatch rejected"

# Mutant 2: SHA length check loosened from exactly 40 to 7-40 characters.
mutate sha-length 's/{40}/{7,40}/' \
    "lock: 39-char SHA rejected"

echo
echo "mutation checks failed: $fails"
[ "$fails" -eq 0 ]
