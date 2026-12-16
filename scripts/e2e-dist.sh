#!/usr/bin/env bash
# End to end on a release archive (macOS, Linux): unpacks it, starts the server on its own runtime and checks
# /yorin.json, pair.json, the CloudStream example extension (local example repository and site), the Mihon example
# extension (the extension host's demo site) and, with SUWAYOMI_JAR set to the pinned Suwayomi-Server jar, the
# Suwayomi proxy (--suwayomi-jar: no download). Only example extensions and local made-up sites are used.
#
#   ./gradlew :server:dist :extension-host:demoSite
#   scripts/e2e-dist.sh server/build/distributions/yorin-server-<version>-<target>.tar.gz [work dir]
set -euo pipefail
archive=$(cd "$(dirname "$1")" && pwd -P)/$(basename "$1")
repo=$(cd "$(dirname "$0")/.." && pwd -P)
work=${2:-$(mktemp -d)}
mkdir -p "$work"
work=$(cd "$work" && pwd -P)
pids=()
cleanup() { for p in "${pids[@]:-}"; do kill "$p" 2>/dev/null || true; done; wait 2>/dev/null || true; }
trap cleanup EXIT
fail() { echo "FAIL: $*" >&2; [ -f "$work/server.log" ] && tail -40 "$work/server.log" >&2; exit 1; }
pass() { echo "ok   $*"; }
free_port() { python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()'; }
wait_http() { for _ in $(seq 1 "${2:-100}"); do curl -fsS -o /dev/null "$1" 2>/dev/null && return 0; sleep 0.2; done; return 1; }
json() { python3 -I -c 'import json,sys; d=json.load(sys.stdin); print(eval(sys.argv[1], {"d": d, "json": json}))' "$1"; }

rm -rf "$work/dist" && mkdir -p "$work/dist"
tar -xzf "$archive" -C "$work/dist"
root=$(ls "$work/dist")
app="$work/dist/$root"
[ -x "$app/runtime/bin/java" ] || fail "no runtime in the archive"
pass "unpacked $root ($(du -sh "$app" | cut -f1) on disk)"

# The CloudStream example: its site on 8099 (the example provider's fixed mainUrl) and a repository next to it.
site="$repo/server/src/test/resources/example/site"
cs3="$repo/server/src/test/resources/example/ExampleProvider.cs3"
mkdir -p "$work/cs-repo"
cp "$cs3" "$work/cs-repo/"
rport=$(free_port)
hash=$(shasum -a 256 "$cs3" | cut -d' ' -f1)
size=$(wc -c < "$cs3" | tr -d ' ')
cat > "$work/cs-repo/repo.json" <<JSON
{"name":"Example repository","manifestVersion":1,"pluginLists":["http://127.0.0.1:$rport/plugins.json"]}
JSON
cat > "$work/cs-repo/plugins.json" <<JSON
[{"name":"Example Site","internalName":"ExampleProvider","url":"http://127.0.0.1:$rport/ExampleProvider.cs3","version":1,"apiVersion":1,"status":1,"authors":["example"],"description":"A fictional site for tests","tvTypes":["Movie","TvSeries"],"language":"en","fileSize":$size,"fileHash":"sha256-$hash"}]
JSON
(cd "$site" && exec python3 -m http.server 8099 --bind 127.0.0.1 >/dev/null 2>&1) & pids+=($!)
(cd "$work/cs-repo" && exec python3 -m http.server "$rport" --bind 127.0.0.1 >/dev/null 2>&1) & pids+=($!)

# The Mihon example: the extension host's demo site (repository and made-up manga site).
demo="$repo/extension-host/build/demo/run-demo-site.sh"
[ -x "$demo" ] || fail "run ./gradlew :extension-host:demoSite first"
mport=$(free_port)
"$demo" 127.0.0.1 127.0.0.1 "$mport" > "$work/demo.log" 2>&1 & pids+=($!)

port=$(free_port)
engines=cloudstream,mihon
extra=()
if [ -n "${SUWAYOMI_JAR:-}" ]; then engines=$engines,suwayomi; extra=(--suwayomi-jar "$SUWAYOMI_JAR"); fi
start=$(python3 -c 'import time; print(time.time())')
"$app/bin/yorin-server" --port "$port" --host 127.0.0.1 --data "$work/data" --engines "$engines" --no-mdns ${extra[@]+"${extra[@]}"} \
    > "$work/server.log" 2>&1 & pids+=($!)
base="http://127.0.0.1:$port"
wait_http "$base/yorin.json" || fail "server did not answer"
ready=$(python3 -c "import time; print(round(time.time()-$start, 2))")
pass "started, /yorin.json answering after ${ready}s"
info=$(curl -fsS "$base/yorin.json")
[ "$(echo "$info" | json 'd["apiVersion"]')" = 1 ] || fail "apiVersion: $info"
token=$(python3 -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["token"])' "$work/data/server.json")
pass "yorin.json: $(echo "$info" | json 'd["version"]'), engines $(echo "$info" | json '[e["id"]+"="+e["status"] for e in d["engines"]]')"
grep -q "yorin://server?url=" "$work/server.log" || fail "no pairing line printed"
pair=$(curl -fsS "$base/$token/pair.json")
[ "$(echo "$pair" | json 'd["payload"]')" = "yorin://server?url=http%3A%2F%2F127.0.0.1%3A$port&token=$token&id=$(echo "$info" | json 'd["serverId"]')" ] || fail "pair.json: $pair"
pass "pair.json payload matches yorin.json and the token"

# CloudStream
wait_http "http://127.0.0.1:8099/index.html" || fail "example site"
curl -fsS -X POST -d "{\"url\":\"http://127.0.0.1:$rport/repo.json\"}" "$base/$token/repos" > /dev/null || fail "add repository"
inst=$(curl -fsS -X POST -d "{\"repoUrl\":\"http://127.0.0.1:$rport/repo.json\",\"internalName\":\"ExampleProvider\"}" "$base/$token/extensions/install")
[ "$(echo "$inst" | json 'd.get("error")')" = None ] || fail "install: $inst"
metas=$(curl -fsS "$base/$token/x/ExampleProvider/catalog/movie/a0r0.json" | json '[m["name"] for m in d["metas"]]')
[ "$metas" = "['Sample Movie One', 'Sample Movie Two']" ] || fail "catalog: $metas"
first=$(curl -fsS "$base/$token/x/ExampleProvider/catalog/movie/a0r0.json" | json 'd["metas"][0]["id"]')
streams=$(curl -fsS "$base/$token/x/ExampleProvider/stream/movie/$first.json" | json 'len(d["streams"])')
[ "$streams" -ge 1 ] || fail "streams: $streams"
pass "CloudStream example: installed, catalog $metas, $streams stream(s)"

# Mihon
wait_http "http://127.0.0.1:$mport/repo/index.min.json" 150 || fail "demo site: $(cat "$work/demo.log")"
call() { curl -fsS -X POST -H 'Content-Type: application/json' -d "$1" "$base/$token/mihon/call"; }
r=$(call "{\"method\":\"repo\",\"args\":{\"url\":\"http://127.0.0.1:$mport/repo/index.min.json\"}}")
apk=$(echo "$r" | json 'd["result"]["extensions"][0]["apkUrl"]')
key=$(echo "$r" | json 'd["result"]["store"]["signingKey"]')
r=$(call "{\"method\":\"install\",\"args\":{\"apkUrl\":\"$apk\",\"signingKeys\":[\"$key\"]}}")
[ "$(echo "$r" | json '"error" in d')" = False ] || fail "mihon install: $r"
src=$(call '{"method":"sources","args":{}}' | json '[s["id"] for s in d["result"] if s["lang"]=="en"][0]')
pop=$(call "{\"method\":\"popular\",\"args\":{\"source\":\"$src\",\"page\":1}}" | json 'len(d["result"]["mangas"])')
[ "$pop" -ge 1 ] || fail "mihon popular: $pop"
pass "Mihon example: installed, $pop popular manga"

# Suwayomi
if [ -n "${SUWAYOMI_JAR:-}" ]; then
    for _ in $(seq 1 300); do
        st=$(curl -fsS "$base/yorin.json" | json '[e for e in d["engines"] if e["id"]=="suwayomi"][0]["status"]')
        [ "$st" = running ] && break
        [ "$st" = failed ] && fail "suwayomi: $(curl -fsS "$base/yorin.json")"
        sleep 0.5
    done
    [ "$st" = running ] || fail "suwayomi did not start"
    about=$(curl -fsS -X POST -H 'Content-Type: application/json' -d '{"query":"{ aboutServer { name version } }"}' "$base/$token/suwayomi/api/graphql")
    pass "Suwayomi through the proxy: $(echo "$about" | json 'd["data"]["aboutServer"]')"
    [ -f "$work/data/suwayomi/Suwayomi-Server-v2.4.2373.jar" ] && fail "the jar was downloaded"
fi
pid=$(pgrep -f "$work/dist/$root/lib/yorin-server.jar" | head -1 || true)
[ -n "$pid" ] && pass "server RSS $(( $(ps -o rss= -p "$pid") / 1024 )) MB"
echo "all checks passed"
