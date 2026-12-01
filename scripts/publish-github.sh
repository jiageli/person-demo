#!/usr/bin/env bash
# 推送当前分支并幂等创建/复用 PR。
# 用法：
#   GITHUB_TOKEN=... BRANCH=feature/xxx BASE=main ./scripts/publish-github.sh
# 说明：
#   - token 只在本进程内存中使用，不写入 git 配置、remote URL 或文件。
#   - 分支已推送、PR 已存在时直接复用，不重复创建。
set -euo pipefail

# 清理外部注入的 git config 环境变量，避免 credential helper 冲突
unset GIT_CONFIG_KEY_0 GIT_CONFIG_VALUE_0 GIT_CONFIG_COUNT 2>/dev/null || true

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BRANCH="${BRANCH:-$(git -C "$ROOT_DIR" rev-parse --abbrev-ref HEAD)}"
BASE="${BASE:-main}"
REPO_SLUG="${REPO_SLUG:-jiageli/person-demo}"
PR_TITLE="${PR_TITLE:-feat: $(git -C "$ROOT_DIR" log -1 --pretty=%s)}"
PR_BODY_FILE="${PR_BODY_FILE:-}"

if [[ -z "${GITHUB_TOKEN:-}" ]]; then
  echo "PUBLISH_FAILED GITHUB_TOKEN is required" >&2
  exit 2
fi
if [[ "$BRANCH" == "main" || "$BRANCH" == "master" ]]; then
  echo "PUBLISH_FAILED refusing to push directly to $BRANCH" >&2
  exit 2
fi
command -v python3 >/dev/null || { echo "PUBLISH_FAILED python3 required" >&2; exit 2; }

AUTH_B64="$(printf 'x-access-token:%s' "$GITHUB_TOKEN" | base64 | tr -d '\n')"

echo "PUBLISH_START repo=$REPO_SLUG branch=$BRANCH base=$BASE"
git -C "$ROOT_DIR" -c credential.helper= \
  -c http.extraHeader="Authorization: Basic $AUTH_B64" \
  push -u origin "$BRANCH"
echo "PUSH_OK branch=$BRANCH"

export GH_TOKEN="$GITHUB_TOKEN" REPO_SLUG BRANCH BASE PR_TITLE PR_BODY_FILE
python3 - <<'PYEOF'
import json
import os
import urllib.error
import urllib.request
import urllib.parse

repo = os.environ["REPO_SLUG"]
branch = os.environ["BRANCH"]
base = os.environ["BASE"]
title = os.environ["PR_TITLE"]
body_file = os.environ.get("PR_BODY_FILE", "")
token = os.environ["GH_TOKEN"]
api = "https://api.github.com"

def call(method, path, payload=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(
        api + path, data=data, method=method,
        headers={
            "Authorization": "Bearer " + token,
            "Accept": "application/vnd.github+json",
            "Content-Type": "application/json",
            "User-Agent": "loopforge-publish",
        })
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)

owner = repo.split("/")[0]
head_q = urllib.parse.quote(f"{owner}:{branch}", safe="")
prs = call("GET", f"/repos/{repo}/pulls?head={head_q}&state=all")
open_prs = [p for p in prs if p.get("state") == "open"]
if open_prs:
    pr = open_prs[0]
    print(f"PR_EXISTS number={pr['number']} url={pr['html_url']} state=open")
    raise SystemExit(0)

merged_prs = [p for p in prs if p.get("merged_at")]
if merged_prs:
    cmp = call("GET", f"/repos/{repo}/compare/{base}...{branch}")
    if cmp.get("ahead_by", 0) == 0:
        pr = merged_prs[0]
        print(f"PR_MERGED number={pr['number']} url={pr['html_url']} merge_commit={pr.get('merge_commit_sha','')[:8]} ahead_by=0")
        raise SystemExit(0)

body = ""
if body_file and os.path.isfile(body_file):
    body = open(body_file, encoding="utf-8").read()
if not body:
    body = "自动化发布：分支 `%s` → `%s`。" % (branch, base)

try:
    pr = call("POST", f"/repos/{repo}/pulls", {
        "title": title, "head": branch, "base": base, "body": body,
    })
except urllib.error.HTTPError as e:
    detail = e.read().decode("utf-8", "replace")[:500]
    print(f"PUBLISH_FAILED http={e.code} detail={detail}")
    raise SystemExit(1)
print(f"PR_CREATED number={pr['number']} url={pr['html_url']} state={pr['state']}")
PYEOF

echo "PUBLISH_OK branch=$BRANCH"
