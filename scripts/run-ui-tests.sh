#!/usr/bin/env bash
#
# End-to-end runner for the PlantArch UI tests:
#
#   Xvfb (virtual display) -> sandbox IDE with robot-server -> uiTest client
#
# The sandbox IDE is started with the sample project
# (src/uiTest/testData/plantarch-sample) and the robot-server plugin on port
# 8082; the `uiTest` task then drives the UI and writes screenshots to
# build/ui-test-screenshots/.
#
# Usage:
#   scripts/run-ui-tests.sh
#
# Environment overrides:
#   ROBOT_PORT          robot-server port          (default 8082)
#   UI_TEST_DISPLAY     X display to use           (default: existing $DISPLAY,
#                       otherwise a fresh Xvfb on :99)
#   IDE_START_TIMEOUT   seconds to wait for the IDE (default 300)
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

PORT="${ROBOT_PORT:-8082}"
DISPLAY_NUM="${UI_TEST_DISPLAY:-:99}"
IDE_START_TIMEOUT="${IDE_START_TIMEOUT:-300}"
SCREENSHOT_DIR="$ROOT/build/ui-test-screenshots"
IDE_LOG="$ROOT/build/ui-tests-ide.log"
TEST_LOG="$ROOT/build/ui-test.log"
SAMPLE_PROJECT="$ROOT/src/uiTest/testData/plantarch-sample"
TRUSTED_XML="$ROOT/build/idea-sandbox/IC-2024.2.5/config/options/trusted-paths.xml"

GRADLE=(./gradlew --no-daemon)
XVFB_PID=""
GRADLE_PID=""

log() { echo "[run-ui-tests] $*"; }

cleanup() {
  local status=$?
  echo ""
  log "cleaning up (exit code $status)"
  if [ -n "$GRADLE_PID" ] && kill -0 "$GRADLE_PID" 2>/dev/null; then
    kill "$GRADLE_PID" 2>/dev/null || true
  fi
  # The IDE is a child of the gradle process but may survive it; kill by the
  # unique robot-server system property.
  local ide_pids
  ide_pids="$(pgrep -f "robot-server.port=$PORT" 2>/dev/null || true)"
  if [ -n "$ide_pids" ]; then
    log "stopping IDE process(es): $ide_pids"
    kill $ide_pids 2>/dev/null || true
    sleep 3
    kill -9 $ide_pids 2>/dev/null || true
  fi
  if [ -n "$XVFB_PID" ] && kill -0 "$XVFB_PID" 2>/dev/null; then
    kill "$XVFB_PID" 2>/dev/null || true
  fi
  exit "$status"
}
trap cleanup EXIT INT TERM

# --- preconditions -----------------------------------------------------------
if curl -s -o /dev/null --max-time 2 "http://127.0.0.1:$PORT/" 2>/dev/null; then
  log "ERROR: something already answers on http://127.0.0.1:$PORT - stop it first." >&2
  exit 1
fi
if [ ! -x "$ROOT/gradlew" ]; then
  log "ERROR: gradlew not found/executable in $ROOT" >&2
  exit 1
fi
if ! command -v pgrep >/dev/null || ! command -v curl >/dev/null; then
  log "ERROR: pgrep and curl are required." >&2
  exit 1
fi

mkdir -p "$SCREENSHOT_DIR"

# --- trust the sample project (avoids the "Trust Project" dialog) ------------
mkdir -p "$(dirname "$TRUSTED_XML")"
python3 - "$TRUSTED_XML" "$SAMPLE_PROJECT" <<'PYEOF'
import os
import sys

path, project = sys.argv[1], sys.argv[2]

# The IDE stores trusted paths in $USER_HOME$ macro form (see the existing
# entry for google-java-format), so register both spellings.
keys = [project]
home = os.path.expanduser("~")
if project.startswith(home + "/"):
    keys.insert(0, "$USER_HOME$/" + project[len(home) + 1:])

skeleton = (
    "<application>\n"
    '  <component name="Trusted.Paths">\n'
    '    <option name="TRUSTED_PROJECT_PATHS">\n'
    "      <map>\n"
    "      </map>\n"
    "    </option>\n"
    "  </component>\n"
    "</application>\n"
)
try:
    with open(path) as f:
        content = f.read()
except FileNotFoundError:
    content = skeleton

added = []
for key in keys:
    if key not in content:
        content = content.replace("      </map>", f'        <entry key="{key}" value="true" />\n      </map>')
        added.append(key)
if added:
    with open(path, "w") as f:
        f.write(content)
print(f"[run-ui-tests] trusted-paths.xml: added {len(added)} entr{'y' if len(added) == 1 else 'ies'}")
PYEOF

# --- 1. virtual display -------------------------------------------------------
if [ -n "${DISPLAY:-}" ]; then
  log "using existing DISPLAY=$DISPLAY"
elif command -v Xvfb >/dev/null; then
  if pgrep -x Xvfb >/dev/null 2>&1; then
    # An Xvfb is already running; assume it serves the target display and reuse
    # it instead of fighting over the display number.
    export DISPLAY="$DISPLAY_NUM"
    log "reusing already-running Xvfb (DISPLAY=$DISPLAY)"
  else
    # No Xvfb running: any lock/socket for the display is stale. Remove it
    # (otherwise "Server is already active" blocks the start) and start fresh.
    # Strip the leading ':' from the display number (:99 -> 99).
    rm -f "/tmp/.X${DISPLAY_NUM#:}-lock" "/tmp/.X11-units/X${DISPLAY_NUM#:}" 2>/dev/null
    Xvfb "$DISPLAY_NUM" -screen 0 1920x1080x24 -nolisten tcp &
    XVFB_PID=$!
    export DISPLAY="$DISPLAY_NUM"
    sleep 2
    if ! kill -0 "$XVFB_PID" 2>/dev/null; then
      log "ERROR: Xvfb failed to start on $DISPLAY_NUM" >&2
      exit 1
    fi
    log "Xvfb started on $DISPLAY_NUM (pid $XVFB_PID)"
  fi
else
  log "ERROR: no DISPLAY and Xvfb not installed - cannot run GUI tests." >&2
  exit 1
fi

# --- 2. start the sandbox IDE with robot-server -------------------------------
log "starting runIdeForUiTests (console log: $IDE_LOG) ..."
"${GRADLE[@]}" runIdeForUiTests >"$IDE_LOG" 2>&1 &
GRADLE_PID=$!

# --- 3. wait for the robot-server ---------------------------------------------
printf '%s' "[run-ui-tests] waiting for robot-server on port $PORT"
READY=0
ATTEMPTS=$((IDE_START_TIMEOUT / 2))
for i in $(seq 1 "$ATTEMPTS"); do
  if ! kill -0 "$GRADLE_PID" 2>/dev/null; then
    echo ""
    log "ERROR: gradle/IDE process exited early - last lines of $IDE_LOG:" >&2
    tail -n 30 "$IDE_LOG" >&2
    exit 1
  fi
  code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 2 "http://127.0.0.1:$PORT/" 2>/dev/null || true)"
  if [ -n "$code" ] && [ "$code" != "000" ]; then
    READY=1
    echo " -> up (HTTP $code after ~$((i * 2))s)"
    break
  fi
  echo -n "."
  sleep 2
done
if [ "$READY" != "1" ]; then
  echo ""
  log "ERROR: robot-server did not come up within ${IDE_START_TIMEOUT}s" >&2
  log "--- IDE log tail ---" >&2
  tail -n 40 "$IDE_LOG" >&2
  exit 1
fi

# The robot-server serves the live UI hierarchy as HTML - useful for debugging
# and for writing xpath locators.
curl -s --max-time 15 "http://127.0.0.1:$PORT/" -o "$SCREENSHOT_DIR/hierarchy.html" 2>/dev/null || true

# --- 4. run the tests ----------------------------------------------------------
log "running uiTest ..."
set +e
"${GRADLE[@]}" uiTest 2>&1 | tee "$TEST_LOG"
TEST_EXIT="${PIPESTATUS[0]}"
set -e

# Dump the hierarchy again so a failure leaves inspectable state behind.
curl -s --max-time 15 "http://127.0.0.1:$PORT/" -o "$SCREENSHOT_DIR/hierarchy-after-tests.html" 2>/dev/null || true

echo ""
log "screenshots:"
ls -la "$SCREENSHOT_DIR"/*.png 2>/dev/null || log "(no screenshots produced)"
log "IDE console log: $IDE_LOG"
log "test log:        $TEST_LOG"
exit "$TEST_EXIT"