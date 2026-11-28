# Pinned native dependency helpers. Sourced by build scripts and tests; not executed.
# Failures call nd_die, which exits the current shell: run checks in a subshell to catch them.

nd_die() {
    echo "native-deps: $*" >&2
    exit 1
}

# nd_read_lock FILE
# Parses FILE strictly and sets ND_RADARE2_SHA and ND_SDB_SHA.
# Accepted lines: blank, '# comment', 'radare2=<40 lowercase hex>', 'sdb=<40 lowercase hex>'.
# Anything else (CRLF, trailing spaces, uppercase, duplicates, missing or extra keys) is rejected.
nd_read_lock() {
    local file=$1 line key val n=0 seen_r2=0 seen_sdb=0
    [ -f "$file" ] || nd_die "lock file missing: $file"
    ND_RADARE2_SHA=""
    ND_SDB_SHA=""
    while IFS= read -r line || [ -n "$line" ]; do
        n=$((n + 1))
        case "$line" in
            ''|'#'*) continue ;;
        esac
        if [[ ! "$line" =~ ^(radare2|sdb)=([0-9a-f]{40})$ ]]; then
            nd_die "$file:$n: malformed line (expected radare2=<40 lowercase hex> or sdb=<40 lowercase hex>)"
        fi
        key=${BASH_REMATCH[1]}
        val=${BASH_REMATCH[2]}
        if [ "$key" = radare2 ]; then
            [ "$seen_r2" -eq 0 ] || nd_die "$file:$n: duplicate radare2 entry"
            seen_r2=1
            ND_RADARE2_SHA=$val
        else
            [ "$seen_sdb" -eq 0 ] || nd_die "$file:$n: duplicate sdb entry"
            seen_sdb=1
            ND_SDB_SHA=$val
        fi
    done < "$file"
    [ "$seen_r2" -eq 1 ] || nd_die "$file: radare2 entry missing"
    [ "$seen_sdb" -eq 1 ] || nd_die "$file: sdb entry missing"
}

# nd_ensure_checkout NAME URL SHA DIR
# Ensures DIR is a pristine checkout of exactly SHA from URL, in detached HEAD mode.
# An existing DIR is verified, never repaired: any mismatch fails closed.
nd_ensure_checkout() {
    local name=$1 url=$2 sha=$3 dir=$4 head origin changes
    [[ "$sha" =~ ^[0-9a-f]{40}$ ]] || nd_die "$name: invalid SHA '$sha'"

    if [ -e "$dir" ]; then
        [ -d "$dir/.git" ] || nd_die "$name: $dir exists but is not a git checkout; remove it to re-fetch"
        origin=$(git -C "$dir" config --get remote.origin.url || true)
        [ "$origin" = "$url" ] || nd_die "$name: origin is '${origin:-none}', expected '$url'"
        head=$(git -C "$dir" rev-parse --verify -q HEAD || true)
        [ "$head" = "$sha" ] || nd_die "$name: HEAD is '${head:-none}', expected $sha; remove $dir to re-fetch"
        if git -C "$dir" symbolic-ref -q HEAD >/dev/null; then
            nd_die "$name: $dir HEAD is attached; expected detached HEAD"
        fi
        changes=$(git -C "$dir" status --porcelain --untracked-files=all --ignored) \
            || nd_die "$name: cannot verify checkout cleanliness"
        [ -z "$changes" ] \
            || nd_die "$name: $dir has local changes; the pinned checkout must stay pristine (patch a copy instead)"
        return 0
    fi

    mkdir -p "$dir"
    git -C "$dir" init -q || { rm -rf "$dir"; nd_die "$name: git init failed"; }
    git -C "$dir" remote add origin "$url" || { rm -rf "$dir"; nd_die "$name: git remote add failed"; }
    if ! git -C "$dir" -c protocol.version=2 fetch -q --depth 1 origin "$sha"; then
        rm -rf "$dir"
        nd_die "$name: could not fetch $sha from $url"
    fi
    git -C "$dir" checkout -q --detach FETCH_HEAD || { rm -rf "$dir"; nd_die "$name: checkout of $sha failed"; }
    head=$(git -C "$dir" rev-parse HEAD)
    [ "$head" = "$sha" ] || { rm -rf "$dir"; nd_die "$name: fetched HEAD $head does not match $sha"; }
}

# nd_copy_pristine SRC DST
# Creates a fresh, disposable working copy of a pinned checkout for build-time patches.
nd_copy_pristine() {
    rm -rf "$2"
    mkdir -p "$(dirname "$2")"
    cp -a "$1" "$2"
}
