#!/usr/bin/env bash
# 停止由 start.sh 启动的 mock-mall 进程。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PID_FILE="$ROOT/.run/mock-mall.pid"

if [ ! -f "$PID_FILE" ]; then
  echo "mock-mall 未在运行（无 PID 文件）"
  exit 0
fi

pid="$(cat "$PID_FILE" 2>/dev/null || true)"
if [ -z "$pid" ] || ! kill -0 "$pid" 2>/dev/null; then
  echo "mock-mall 未在运行（清理过期 PID 文件）"
  rm -f "$PID_FILE"
  exit 0
fi

echo "停止 mock-mall (PID $pid)..."
kill -TERM "$pid" 2>/dev/null || true

for ((i = 0; i < 50; i++)); do
  if ! kill -0 "$pid" 2>/dev/null; then
    rm -f "$PID_FILE"
    echo "mock-mall 已停止"
    exit 0
  fi
  sleep 0.1
done

echo "进程未在 5 秒内退出，强制结束..."
kill -KILL "$pid" 2>/dev/null || true
rm -f "$PID_FILE"
echo "mock-mall 已停止"
