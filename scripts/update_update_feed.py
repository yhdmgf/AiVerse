#!/usr/bin/env python3
"""在 GitHub Release 发布成功后更新 GitCode 更新源里的 stable.json / rc.json。

环境变量：
  RELEASE_TAG         GitHub Release tag，例如 v1.0.8-rc1
  GITHUB_TOKEN        可选，读取 GitHub Release API
  GITCODE_TOKEN       GitCode 访问令牌（推送 update-feed 分支）
  GH_REPO             默认 yhdmgf/AiVerse
  UPDATE_FEED_BRANCH  默认 update-feed
  FEED_REPO_GIT_URL   可选覆盖仓库地址（本地测试用，可包含 {token}）
  RELEASE_JSON_FILE   可选本地 Release JSON（本地测试用）
"""

import json
import os
import shutil
import subprocess
import tempfile
import urllib.parse
import urllib.request
from pathlib import Path

GH_REPO = os.environ.get("GH_REPO", "yhdmgf/AiVerse")
GITCODE_TOKEN = os.environ.get("GITCODE_TOKEN", "")
BRANCH = os.environ.get("UPDATE_FEED_BRANCH", "update-feed")
MIRROR_REPO = os.environ.get("GITCODE_REPO", "aiverse/aiverse")


def fail_sanitized(message: str) -> None:
    if GITCODE_TOKEN:
        message = message.replace(GITCODE_TOKEN, "***")
    raise SystemExit(message)


def load_release() -> dict:
    local_file = os.environ.get("RELEASE_JSON_FILE", "")
    if local_file:
        return json.loads(Path(local_file).read_text(encoding="utf-8"))
    tag = os.environ.get("RELEASE_TAG", "")
    if not tag:
        fail_sanitized("缺少 RELEASE_TAG")
    url = f"https://api.github.com/repos/{GH_REPO}/releases/tags/{urllib.parse.quote(tag)}"
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "aiverse-update-feed",
    }
    token = os.environ.get("GITHUB_TOKEN", "")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=60) as resp:
        return json.loads(resp.read().decode("utf-8"))


def build_feed(rel: dict) -> dict:
    tag = rel["tag_name"]
    assets = []
    for asset in rel.get("assets") or []:
        name = asset.get("name")
        url = asset.get("browser_download_url")
        if not name or not url:
            continue
        item = {
            "name": name,
            "size": int(asset.get("size") or 0),
        }
        digest = asset.get("digest")
        if digest:
            item["digest"] = digest
        item["content_type"] = asset.get("content_type") or "application/octet-stream"
        item["browser_download_url"] = url
        item["mirror_download_url"] = (
            f"https://gitcode.com/{MIRROR_REPO}/releases/download/"
            f"{urllib.parse.quote(tag)}/{urllib.parse.quote(name)}"
        )
        assets.append(item)
    return {
        "tag_name": tag,
        "name": rel.get("name") or tag,
        "body": rel.get("body") or "",
        "prerelease": bool(rel.get("prerelease", False)),
        "draft": bool(rel.get("draft", False)),
        "published_at": rel.get("published_at") or rel.get("created_at"),
        "assets": assets,
    }


def run_git(args: list[str], cwd: str | None = None) -> str:
    proc = subprocess.run(
        ["git", *args],
        cwd=cwd,
        text=True,
        capture_output=True,
    )
    if proc.returncode != 0:
        detail = (proc.stdout + "\n" + proc.stderr).strip()
        fail_sanitized(f"git {' '.join(args[:2])} 失败: {detail[-2000:]}")
    return proc.stdout.strip()


def write_feed(path: Path, entry: dict) -> None:
    path.write_text(
        json.dumps([entry], ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )


def main() -> None:
    if not GITCODE_TOKEN and not os.environ.get("FEED_REPO_GIT_URL"):
        fail_sanitized("缺少 GITCODE_TOKEN")

    release = load_release()
    tag = release["tag_name"]
    is_rc = bool(release.get("prerelease")) or "-rc" in tag.lower()
    entry = build_feed(release)

    remote = os.environ.get(
        "FEED_REPO_GIT_URL",
        "https://oauth2:{token}@gitcode.com/aiverse/aiverse.git",
    ).replace("{token}", urllib.parse.quote(GITCODE_TOKEN, safe=""))

    tmpdir = tempfile.mkdtemp(prefix="aiverse-feed-")
    try:
        run_git(["clone", "--depth", "1", "--branch", BRANCH, remote, tmpdir])
        repo = Path(tmpdir)
        run_git(["config", "user.name", "yhdmgf"], cwd=tmpdir)
        run_git(
            ["config", "user.email", "225713231+yhdmgf@users.noreply.github.com"],
            cwd=tmpdir,
        )

        targets = ["rc.json"] if is_rc else ["stable.json", "rc.json"]
        for name in targets:
            write_feed(repo / name, entry)

        run_git(["add", *targets], cwd=tmpdir)
        if not run_git(["status", "--porcelain"], cwd=tmpdir):
            print(f"更新源已是最新: {tag}")
            return
        message = (
            f"chore(feed): 更新 rc.json 至 {tag}"
            if is_rc
            else f"chore(feed): 更新 stable.json / rc.json 至 {tag}"
        )
        run_git(["commit", "-m", message], cwd=tmpdir)
        run_git(["push", "origin", f"HEAD:{BRANCH}"], cwd=tmpdir)
        print(f"已更新 {', '.join(targets)} -> {tag}")
    finally:
        shutil.rmtree(tmpdir, ignore_errors=True)


if __name__ == "__main__":
    main()
