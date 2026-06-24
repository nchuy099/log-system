#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SERVICE_DIR="$ROOT_DIR/log-ingest-service"
RUNTIME_DIR="$ROOT_DIR/runtime/cluster"
PID_DIR="$RUNTIME_DIR/pids"
LOG_DIR="$RUNTIME_DIR/logs"
NGINX_PREFIX="$ROOT_DIR/runtime/nginx"
NGINX_CONFIG="$ROOT_DIR/infra/nginx/nginx.conf"

if ! command -v nginx >/dev/null 2>&1; then
  echo "nginx is required but not installed" >&2
  exit 1
fi

mkdir -p "$PID_DIR" "$LOG_DIR" "$NGINX_PREFIX/logs"

for name in instance1 instance2 instance3 nginx; do
  pid_file="$PID_DIR/$name.pid"
  if [[ -f "$pid_file" ]] && kill -0 "$(cat "$pid_file")" 2>/dev/null; then
    echo "$name is already running with pid $(cat "$pid_file")" >&2
    exit 1
  fi
done

(
  cd "$SERVICE_DIR"
  ./gradlew build
)

JAR_PATH="$(find "$SERVICE_DIR/build/libs" -maxdepth 1 -name '*.jar' ! -name '*plain.jar' | head -n 1)"
if [[ -z "$JAR_PATH" ]]; then
  echo "could not find built ingest-service jar" >&2
  exit 1
fi

for name in instance1 instance2 instance3; do
  nohup java -jar "$JAR_PATH" --spring.profiles.active="$name" \
    >"$LOG_DIR/$name.log" 2>&1 &
  echo $! > "$PID_DIR/$name.pid"
done

nohup nginx -p "$NGINX_PREFIX/" -c "$NGINX_CONFIG" -g 'daemon off;' \
  >"$LOG_DIR/nginx.log" 2>&1 &
echo $! > "$PID_DIR/nginx.pid"

echo "ingest cluster started"
echo "lb:    http://localhost:8080/logs"
echo "stats: http://localhost:8081/stats http://localhost:8082/stats http://localhost:8083/stats"
