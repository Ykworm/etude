#!/usr/bin/env bash
# 一键后台启动 mock-mall 的 5 个服务（3 HTTP + 2 gRPC），等待全部健康检查就绪后返回。
# 用法：./start.sh [-base-port 18100] [-host 127.0.0.1] [-data /path/to/data]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

RUN_DIR="$ROOT/.run"
BIN_DIR="$ROOT/bin"
BIN="$BIN_DIR/mock-mall"
PID_FILE="$RUN_DIR/mock-mall.pid"
LOG_FILE="$RUN_DIR/mock-mall.log"

BASE_PORT=18100
HOST=127.0.0.1

args=("$@")
for ((i = 0; i < ${#args[@]}; i++)); do
  arg="${args[$i]}"
  case "$arg" in
    -base-port)
      if ((i + 1 < ${#args[@]})); then BASE_PORT="${args[$((i + 1))]}"; fi
      ;;
    -base-port=*) BASE_PORT="${arg#*=}" ;;
    -host)
      if ((i + 1 < ${#args[@]})); then HOST="${args[$((i + 1))]}"; fi
      ;;
    -host=*) HOST="${arg#*=}" ;;
  esac
done
if ! [[ "$BASE_PORT" =~ ^[0-9]+$ ]]; then
  echo "错误：-base-port 必须是数字，当前为：$BASE_PORT" >&2
  exit 1
fi
CHECK_HOST="$HOST"
if [ "$CHECK_HOST" = "0.0.0.0" ] || [ "$CHECK_HOST" = "::" ] || [ "$CHECK_HOST" = "localhost" ]; then
  CHECK_HOST="127.0.0.1"
fi

SERVICES=(iam user product inventory order)
SCHEMES=(http http grpc grpc http)
ports=()
for ((i = 0; i < 5; i++)); do
  ports[$i]=$((BASE_PORT + i + 1))
done

all_healthy() {
  "$BIN" -healthcheck -host "$CHECK_HOST" -base-port "$BASE_PORT" >/dev/null 2>&1
}

print_endpoints() {
  echo "mock-mall 已就绪："
  for ((i = 0; i < 5; i++)); do
    printf '  %-9s %s://%s:%s\n' "${SERVICES[$i]}" "${SCHEMES[$i]}" "$CHECK_HOST" "${ports[$i]}"
  done
  echo "  PID: $(cat "$PID_FILE")"
  echo "  日志: $LOG_FILE"
}

mkdir -p "$RUN_DIR" "$BIN_DIR"

if [ -f "$PID_FILE" ]; then
  old_pid="$(cat "$PID_FILE" 2>/dev/null || true)"
  if [ -n "$old_pid" ] && kill -0 "$old_pid" 2>/dev/null; then
    if [ ! -x "$BIN" ]; then
      go build -o "$BIN" ./cmd/mall
    fi
    echo "mock-mall 已在运行 (PID $old_pid)，等待健康检查..."
    for ((i = 0; i < 50; i++)); do
      if all_healthy; then
        print_endpoints
        exit 0
      fi
      sleep 0.2
    done
    echo "错误：已有进程在运行但健康检查未通过，请先执行 ./stop.sh" >&2
    exit 1
  fi
  rm -f "$PID_FILE"
fi

echo "编译 mock-mall..."
go build -o "$BIN" ./cmd/mall

echo "启动 mock-mall..."
nohup "$BIN" "$@" </dev/null >>"$LOG_FILE" 2>&1 &
pid=$!
echo "$pid" > "$PID_FILE"

for ((i = 0; i < 100; i++)); do
  if all_healthy; then
    print_endpoints
    exit 0
  fi
  if ! kill -0 "$pid" 2>/dev/null; then
    echo "错误：mock-mall 启动失败，日志如下：" >&2
    tail -n 30 "$LOG_FILE" >&2 || true
    rm -f "$PID_FILE"
    exit 1
  fi
  sleep 0.2
done

echo "错误：等待健康检查超时，日志如下：" >&2
tail -n 30 "$LOG_FILE" >&2 || true
kill -TERM "$pid" 2>/dev/null || true
rm -f "$PID_FILE"
exit 1
