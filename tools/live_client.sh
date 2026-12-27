#!/bin/bash
# Runs only HushClientTest's live client, which follows the lines of a command file as they are added to it (see its live()).
#   tools/live_client.sh /path/to/commands.txt      (JAVA_HOME: a JDK 25)
# Screenshots land in build/run/clientGameTest/screenshots. The trimmed client test list is put back when it ends.
set -e
cd "$(dirname "$0")/.."
F=src/gametest/resources/fabric.mod.json
KEEP=$(mktemp)
cp "$F" "$KEEP"
trap 'cp "$KEEP" "$F"; rm -f "$KEEP"' EXIT
python3 - "$F" <<'P'
import json, sys
d = json.load(open(sys.argv[1]))
d['entrypoints']['fabric-client-gametest'] = ['dev.rick.jjk.test.HushClientTest']
json.dump(d, open(sys.argv[1], 'w'), indent=2)
P
export JJK_SKIP_GROUND=1 JJK_LIVE="$(realpath "$1")" LIBGL_ALWAYS_SOFTWARE=1
xvfb-run -a -s "-screen 0 1280x800x24" ./gradlew runClientGameTest --console=plain
