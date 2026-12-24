#!/bin/bash
# Tako-j 公网站点发布脚本
# 发布内容 = prototype/ 全部页面（排除 HANDOFF.md）+ docs/04-数据交互图.html
# 站点是公开的，任何拿到链接的人都能访问；docs/ 里的 01-03 文档不发布。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SITE="$ROOT/.deploy-site"

rm -rf "$SITE"
mkdir -p "$SITE"
rsync -a --exclude 'HANDOFF.md' "$ROOT/prototype/" "$SITE/"

# 数据交互图：单文件、自包含（SVG 内联），用 ASCII 文件名避免 URL 编码
cp "$ROOT/docs/04-数据交互图.html" "$SITE/data-flow.html"

echo "发布目录内容："
ls -1 "$SITE"
echo
echo "确认 public 可访问后调用 website_deploy："
echo "  path=$SITE  source_path=$ROOT/prototype  project_name='Tako-j 控制台原型'  node_id=477037521035675"
echo "  （source_path 用 prototype/ 而不是仓库根：docs/reference/workbuddy-enterprise 有 588MB，"
echo "    指仓库根会被源码包上限拒掉）"
