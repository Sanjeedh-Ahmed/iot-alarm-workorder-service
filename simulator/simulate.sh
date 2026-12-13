#!/usr/bin/env bash
#
# Marina Tower device simulator.
# Pretends to be the 5 devices and sends their messages to the app, in each vendor's own format:
#
#   Step 1  all 5 devices send normal readings                 -> no alarms
#   Step 2  leak sensor LEAK-201 detects water                 -> CRITICAL alarm + work order
#   Step 3  FCU-302 reports fault code 05                      -> HIGH alarm + work order
#   Step 4  TMP-101 stays above 28 °C for more than 5 minutes  -> MEDIUM alarm + work order
#   Step 5  print the active alarms and open work orders
#
# The 5 minutes are NOT waited for: each message carries its own time, and the alarm rule
# reads those times. So the messages are stamped one minute apart and sent straight away.
#
# Usage:   ./simulator/simulate.sh
#          BASE_URL=http://localhost:8081 ./simulator/simulate.sh
# Run it again: no new alarms or work orders appear (no duplicates while an alarm is active).

set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"

# API key: from the environment, else from the .env file in the project folder. Never printed.
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
if [ -z "${API_KEY:-}" ] && [ -f "$PROJECT_DIR/.env" ]; then
    API_KEY="$(sed -n 's/^API_KEY=//p' "$PROJECT_DIR/.env")"
fi
if [ -z "${API_KEY:-}" ]; then
    echo "API_KEY is not set (put it in .env or export it)"; exit 1
fi

# ---------- helpers ----------

# format_time <epoch seconds> <date format>, in UTC (works on macOS and Linux)
format_time() {
    date -u -d "@$1" "+$2" 2>/dev/null || date -u -r "$1" "+$2"
}

# send <device type> <content type> <body> <what this message is>
send() {
    local status
    status=$(curl -s -o /tmp/marina-sim-response.json -w '%{http_code}' -X POST "$BASE_URL/ingest/$1" \
        -H "X-API-Key: $API_KEY" -H "Content-Type: $2" --data-raw "$3")
    if [ "$status" != "201" ]; then
        echo "  FAILED ($status): $4"
        cat /tmp/marina-sim-response.json; echo
        exit 1
    fi
    echo "  sent  $4"
}

# Vendor A, temperature sensor: JSON, time in epoch seconds
send_temperature() {   # <device> <epoch seconds> <°C> <battery %>
    send temperature application/json "{\"devId\":\"$1\",\"ts\":$2,\"t\":$3,\"bat\":$4}" \
        "$1  temperature $3 °C, battery $4 %   at $(format_time "$2" '%H:%M') UTC"
}

# Vendor B, leak sensor: text "ID|ISO time|state|voltage"
send_leak() {          # <device> <epoch seconds> <0 or 1> <volts>
    send leak text/plain "$1|$(format_time "$2" '%Y-%m-%dT%H:%M:%SZ')|$3|$4V" \
        "$1 leak $3, battery $4 V            at $(format_time "$2" '%H:%M') UTC"
}

# Vendor C, FCU: JSON with a hex payload, time in Gulf time (UTC+4)
send_fcu() {           # <device> <epoch seconds> <hex data: fan, fault, setpoint>
    local gulf_time
    gulf_time=$(format_time $(( $2 + 4 * 3600 )) '%Y-%m-%d %H:%M:%S')
    send fcu application/json "{\"serial\":\"$1\",\"time\":\"$gulf_time\",\"data\":\"$3\"}" \
        "$1  data $3                     at $(format_time "$2" '%H:%M') UTC"
}

# GET and print the JSON (pretty if python3 is available)
show() {
    echo; echo "GET $1"
    curl -s "$BASE_URL$1" -H "X-API-Key: $API_KEY" > /tmp/marina-sim-response.json
    python3 -m json.tool /tmp/marina-sim-response.json 2>/dev/null || cat /tmp/marina-sim-response.json
}

# ---------- the scenario ----------

# Start 10 minutes ago, on a whole minute, so the last message is about now.
NOW=$(date -u +%s)
START=$(( NOW / 60 * 60 - 600 ))
MINUTE=60

echo "Marina Tower simulator -> $BASE_URL"

echo; echo "Step 1: all 5 devices send normal readings"
send_temperature TMP-101  $START 24.5 87
send_temperature TMP-102  $START 23.8 90
send_leak        LEAK-201 $START 0 3.6
send_fcu         FCU-301  $START 01001A     # fan on, no fault, setpoint 26 °C
send_fcu         FCU-302  $START 010018     # fan on, no fault, setpoint 24 °C

echo; echo "Step 2: water leak in the pantry"
send_leak        LEAK-201 $(( START + MINUTE )) 1 3.6

echo; echo "Step 3: FCU-302 (server room) reports fault code 05"
send_fcu         FCU-302  $(( START + MINUTE )) 01051A

echo; echo "Step 4: TMP-101 above 28 °C, one reading a minute; the alarm is due 5 minutes after the first"
RISE_START=$(( START + 2 * MINUTE ))
TEMPERATURES=(28.6 29.1 29.4 29.8 30.2 30.5 30.7)
for i in "${!TEMPERATURES[@]}"; do
    send_temperature TMP-101 $(( RISE_START + i * MINUTE )) "${TEMPERATURES[$i]}" 86
done

echo; echo "Step 5: result"
show "/alarms?status=active"
show "/work-orders?status=OPEN"

rm -f /tmp/marina-sim-response.json
