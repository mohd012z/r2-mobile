#!/usr/bin/env bash
# Regression tests for scripts/lib/native-deps.sh. Uses local bare repos as upstreams; no network.
set -uo pipefail

HERE="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=scripts/lib/native-deps.sh
. "$HERE/scripts/lib/native-deps.sh"

T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.invalid
export GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.invalid

pass=0
fail=0
ok()   { pass=$((pass + 1)); echo "PASS: $1"; }
bad()  { fail=$((fail + 1)); echo "FAIL: $1"; }
expect_pass() { local d=$1; shift; if ( "$@" ) >/dev/null 2>&1; then ok "$d"; else bad "$d"; fi; }
expect_fail() { local d=$1; shift; if ( "$@" ) >/dev/null 2>&1; then bad "$d"; else ok "$d"; fi; }

# Upstream fixtures: two commits per repo, so an "old" and a "new" revision exist.
make_upstream() {
    local name=$1 w="$T/work-$1"
    git init -q "$w"
    (cd "$w" && echo one > f && git add f && git commit -qm one && echo two >> f && git commit -qam two)
    git clone -q --bare "$w" "$T/up/$name.git"
    # Shallow fetch by full SHA is allowed by GitHub; the local fixture must allow it too.
    git -C "$T/up/$name.git" config uploadpack.allowAnySHA1InWant true
}
mkdir -p "$T/up"
make_upstream radare2
make_upstream sdb
R2_URL="file://$T/up/radare2.git"
SDB_URL="file://$T/up/sdb.git"
R2_OLD=$(git -C "$T/work-radare2" rev-parse HEAD~1)
R2_NEW=$(git -C "$T/work-radare2" rev-parse HEAD)
SDB_OLD=$(git -C "$T/work-sdb" rev-parse HEAD~1)
MISSING=1234567890abcdef1234567890abcdef12345678

# ---- lock file: valid input
write_lock() { printf '%b' "$1" > "$T/lock"; }

write_lock "radare2=$R2_OLD\nsdb=$SDB_OLD\n"
expect_pass "lock: valid file parses" nd_read_lock "$T/lock"
out=$( nd_read_lock "$T/lock" && echo "$ND_RADARE2_SHA $ND_SDB_SHA" )
if [ "$out" = "$R2_OLD $SDB_OLD" ]; then ok "lock: values extracted correctly"; else bad "lock: values extracted correctly"; fi

write_lock "# comment\n\nradare2=$R2_OLD\n# another\nsdb=$SDB_OLD\n"
expect_pass "lock: comments and blank lines allowed" nd_read_lock "$T/lock"

# ---- lock file: malformed input must be rejected
write_lock "radare2=$R2_OLD\n"
expect_fail "lock: missing sdb entry rejected" nd_read_lock "$T/lock"

write_lock "sdb=$SDB_OLD\n"
expect_fail "lock: missing radare2 entry rejected" nd_read_lock "$T/lock"

write_lock "radare2=$R2_OLD\nradare2=$R2_NEW\nsdb=$SDB_OLD\n"
expect_fail "lock: duplicate radare2 rejected" nd_read_lock "$T/lock"

write_lock "radare2=$R2_OLD\nsdb=$SDB_OLD\nsdb=$SDB_OLD\n"
expect_fail "lock: duplicate sdb rejected" nd_read_lock "$T/lock"

write_lock "radare2=$R2_OLD\nsdb=$SDB_OLD\nextra=$R2_OLD\n"
expect_fail "lock: unknown key rejected" nd_read_lock "$T/lock"

write_lock "radare2=${R2_OLD:0:39}\nsdb=$SDB_OLD\n"
expect_fail "lock: 39-char SHA rejected" nd_read_lock "$T/lock"

write_lock "radare2=${R2_OLD}0\nsdb=$SDB_OLD\n"
expect_fail "lock: 41-char SHA rejected" nd_read_lock "$T/lock"

write_lock "radare2=$(echo "$R2_OLD" | tr a-f A-F)\nsdb=$SDB_OLD\n"
expect_fail "lock: uppercase SHA rejected" nd_read_lock "$T/lock"

write_lock "radare2=master\nsdb=$SDB_OLD\n"
expect_fail "lock: branch name instead of SHA rejected" nd_read_lock "$T/lock"

write_lock "radare2=$R2_OLD\r\nsdb=$SDB_OLD\r\n"
expect_fail "lock: CRLF line endings rejected" nd_read_lock "$T/lock"

write_lock "radare2=$R2_OLD \nsdb=$SDB_OLD\n"
expect_fail "lock: trailing whitespace rejected" nd_read_lock "$T/lock"

write_lock "radare2=$R2_OLD # inline comment\nsdb=$SDB_OLD\n"
expect_fail "lock: inline comment rejected" nd_read_lock "$T/lock"

write_lock ""
expect_fail "lock: empty file rejected" nd_read_lock "$T/lock"

expect_fail "lock: missing file rejected" nd_read_lock "$T/does-not-exist"

# ---- checkout: fresh fetch of an exact revision
D="$T/co/radare2"
expect_pass "checkout: fresh fetch of pinned SHA" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"
if [ "$(git -C "$D" rev-parse HEAD 2>/dev/null)" = "$R2_OLD" ]; then ok "checkout: HEAD is exactly the pinned SHA"; else bad "checkout: HEAD is exactly the pinned SHA"; fi
if [ -z "$(git -C "$D" status --porcelain)" ]; then ok "checkout: fresh checkout is clean"; else bad "checkout: fresh checkout is clean"; fi

# Existing matching clean checkout is accepted without refetching.
expect_pass "checkout: existing matching clean checkout accepted" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"

# ---- checkout: incorrect and missing revisions
expect_fail "checkout: SHA absent from upstream rejected" nd_ensure_checkout radare2 "$R2_URL" "$MISSING" "$T/co/absent"
if [ ! -e "$T/co/absent" ]; then ok "checkout: failed fetch leaves no partial directory"; else bad "checkout: failed fetch leaves no partial directory"; fi

expect_fail "checkout: invalid SHA format rejected" nd_ensure_checkout radare2 "$R2_URL" "master" "$T/co/badfmt"

# ---- checkout: missing dependency
expect_fail "checkout: unreachable upstream rejected" nd_ensure_checkout sdb "file://$T/up/nope.git" "$SDB_OLD" "$T/co/nodep"
if [ ! -e "$T/co/nodep" ]; then ok "checkout: unreachable upstream leaves no partial directory"; else bad "checkout: unreachable upstream leaves no partial directory"; fi

# ---- existing checkout mismatches must fail closed
expect_fail "existing: HEAD at a different revision rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_NEW" "$D"

git -C "$D" config remote.origin.url "file://$T/elsewhere.git"
expect_fail "existing: origin URL mismatch rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"
git -C "$D" config remote.origin.url "$R2_URL"

echo "change" >> "$D/f"
expect_fail "existing: modified tracked file rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"
git -C "$D" checkout -q -- f

echo "stray" > "$D/untracked.txt"
expect_fail "existing: untracked file rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"
rm -f "$D/untracked.txt"
expect_pass "existing: restored checkout accepted again" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"

# Ignored inputs and an attached HEAD must not pass the pristine checkout gate.
printf 'ignored.txt\n' >> "$D/.git/info/exclude"
echo stray > "$D/ignored.txt"
expect_fail "existing: ignored file rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"
rm -f "$D/ignored.txt"
git -C "$D" checkout -qb attached
expect_fail "existing: attached HEAD rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"
git -C "$D" checkout -q --detach "$R2_OLD"
expect_pass "existing: detached pristine checkout accepted" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"

mkdir -p "$T/co/notgit"
expect_fail "existing: non-git directory rejected" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$T/co/notgit"

# ---- copy isolation: patching a copy must not touch the pinned checkout
nd_copy_pristine "$D" "$T/co/patched"
echo "patched" >> "$T/co/patched/f"
if [ -z "$(git -C "$D" status --porcelain)" ]; then ok "copy: patching a copy leaves the pinned checkout clean"; else bad "copy: patching a copy leaves the pinned checkout clean"; fi
expect_pass "copy: pinned checkout still accepted after patching a copy" nd_ensure_checkout radare2 "$R2_URL" "$R2_OLD" "$D"

echo
echo "passed: $pass  failed: $fail"
[ "$fail" -eq 0 ]
