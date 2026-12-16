#!/usr/bin/env bash

set -euo pipefail

SERVER_JAR="$1"
WORK_DIR="$2"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPOSITORY_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"

: "${BYTECHEF_DISCORD_PRIVATE_KEY_PEM:?must name the file to write the Discord test key to}"
: "${BYTECHEF_WHATSAPP_VERIFY_TOKEN:?must be set}"

HEALTH_URL="http://127.0.0.1:${SERVER_PORT:-9555}/actuator/health"
STARTUP_TIMEOUT_SECONDS=600

mkdir -p "$WORK_DIR"

openssl genpkey -algorithm ed25519 -out "$BYTECHEF_DISCORD_PRIVATE_KEY_PEM"

DISCORD_PUBLIC_KEY="$(openssl pkey -in "$BYTECHEF_DISCORD_PRIVATE_KEY_PEM" -pubout -outform DER | tail -c 32 | od -An -v -tx1 | tr -d ' \n')"
export DISCORD_PUBLIC_KEY

nohup node "$REPOSITORY_DIR/client/test/playwright/utils/scriptedEmbeddings.ts" > "$WORK_DIR/embeddings.log" 2>&1 &
echo $! > "$WORK_DIR/embeddings.pid"

SPRING_PROFILES_ACTIVE=dev,playwright nohup java -Xmx4g --enable-native-access=ALL-UNNAMED -jar "$SERVER_JAR" \
    "--spring.config.additional-location=file:$SCRIPT_DIR/" > "$WORK_DIR/server.log" 2>&1 &
SERVER_PID=$!
echo "$SERVER_PID" > "$WORK_DIR/server.pid"

SECONDS=0

until curl -sf -m 5 -o /dev/null "$HEALTH_URL"; do
    if ! kill -0 "$SERVER_PID" 2> /dev/null; then
        echo "The server stopped while it was starting" >&2
        tail -n 200 "$WORK_DIR/server.log" >&2
        exit 1
    fi

    if (( SECONDS > STARTUP_TIMEOUT_SECONDS )); then
        echo "The server was not healthy after $STARTUP_TIMEOUT_SECONDS seconds" >&2
        tail -n 200 "$WORK_DIR/server.log" >&2
        exit 1
    fi

    sleep 3
done

echo "The server is healthy after $SECONDS seconds"
