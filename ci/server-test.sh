#!/usr/bin/env bash
# Starts a Minecraft server, waits for "Done (", stops it, and checks the log.
# Usage: server-test.sh <server-dir> <expected-log-regex> -- <start command...>
set -u
DIR="$1"; EXPECT="$2"; shift 3
cd "$DIR"
echo "eula=true" > eula.txt
rm -f console.in; mkfifo console.in
sleep infinity > console.in &
KEEP=$!
"$@" < console.in > server.log 2>&1 &
PID=$!
ok=0
for i in $(seq 1 900); do
  if grep -q 'Done (' server.log; then ok=1; break; fi
  if ! kill -0 "$PID" 2>/dev/null; then break; fi
  sleep 1
done
sleep 5
echo "stop" > console.in
for i in $(seq 1 120); do kill -0 "$PID" 2>/dev/null || break; sleep 1; done
kill "$PID" 2>/dev/null || true
kill "$KEEP" 2>/dev/null || true
echo "================ last 80 log lines ================"
tail -n 80 server.log
echo "==================================================="
if [ "$ok" != "1" ]; then echo "::error::Server did not finish starting"; exit 1; fi
if ! grep -Eq "$EXPECT" server.log; then echo "::error::Expected log line not found: $EXPECT"; exit 1; fi
# The config self-test breaks its own sample file on purpose, so that file's warnings don't count.
if [ -f config/logiclib-selftest ] && ! grep -q "LogicLib config selftest PASS" server.log; then echo "::error::The config self-test didn't pass:"; grep "config selftest" server.log; exit 1; fi
if grep -q "min_format" server.log; then echo "::error::pack.mcmeta warning:"; grep "min_format" server.log; exit 1; fi
if grep -i "logiclib" server.log | grep -v "selftest-sample.json" | grep -Eiq "exception|error|could not load|failed"; then
  echo "::error::LogicLib problem in the log:"; grep -i "logiclib" server.log | grep -v "selftest-sample.json" | grep -Ei "exception|error|could not load|failed"; exit 1
fi
echo "PASS: server started, LogicLib loaded with no errors."
