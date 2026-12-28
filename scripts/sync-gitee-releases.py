#!/usr/bin/env python3
"""把 GitHub 上已有的 Release APK 历史资产同步到 Gitee（幂等可重跑）。

Gitee 个人/社区版限制：单文件 100MB、单仓库附件总容量 1GiB。因此本脚本在 `--all`
模式下会按容量保留最新且完整的一批 Release：以 1GiB 扣除 32MiB 安全余量作为预算，
从最新版本向前累加，放不下的旧版本会整版删除其 APK 附件（Release 公告和源码包保留），
再上传新版本；任何版本都必须 3 个 APK 全部成功，失败会回滚该版本已上传的 APK，
不会留下「只传了 1~2 个 APK」的半截版本。

用法：
  GITEE_TOKEN=<token> python3 scripts/sync-gitee-releases.py            # 同步保留集合
  GITEE_TOKEN=<token> python3 scripts/sync-gitee-releases.py --all      # 按容量保留最新完整版本
  python3 scripts/sync-gitee-releases.py --all --dry-run                # 只打印容量清理/同步计划

可选环境变量：
  GH_REPO             GitHub 仓库，默认 yhdmgf/AiVerse
  GITEE_OWNER         Gitee 用户名/owner path，默认 yhdmgf
  GITEE_REPO          Gitee 仓库名，默认 aiverse
  GITEE_TOKEN         Gitee 个人访问令牌（--dry-run 可省略）
  GITHUB_TOKEN        GitHub 令牌（可选，提高 API 限额）
  GITHUB_DOWNLOAD_PROXY  下载 GitHub Release 附件时使用的反代前缀，多个用逗号分隔
  RELEASE_FILTER      Python 正则，覆盖自动推导，仅同步匹配 tag_name 的 Release
  KEEP_STABLE         保留的正式版数量，默认 3
  GITEE_CAPACITY_BYTES  Gitee 附件总容量上限，默认 1GiB
  GITEE_CAPACITY_MARGIN 安全余量，默认 32MiB

Gitee v5 说明：
  - 认证：统一用 Authorization: Bearer <token> header，避免 token 进 URL / 日志
  - 创建 Release：tag 不存在时自动在 target_commitish(main) 上创建，无需等待镜像同步
  - 上传附件：POST /releases/{release_id}/attach_files，multipart/form-data，
    文件字段名为 file、带 filename，定位用 release_id（整数）而非 tag
  - prerelease 标记：本次未依赖，GitHub 的 prerelease 状态不同步

只同步 .apk：GitHub Release 里的 release-body.md 之类正文文件不再上传（历史遗留的
同名附件会被顺手删掉）。幂等判定按「全部附件名」比对，而不只是 APK，否则非 APK 文件
每次跑都会重复堆一份。
"""

import http.client
import json
import os
import re
import shutil
import ssl
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

UA = "aiverse-gitee-sync"

GH_REPO = os.environ.get("GH_REPO", "yhdmgf/AiVerse")
GITEE_OWNER = os.environ.get("GITEE_OWNER", "yhdmgf")
GITEE_REPO = os.environ.get("GITEE_REPO", "aiverse")
GITEE_TOKEN = os.environ.get("GITEE_TOKEN", "")
if not GITEE_TOKEN:
    _sync_git_url = os.environ.get("SYNC_GIT_URL", "")
    if _sync_git_url:
        GITEE_TOKEN = urllib.parse.urlsplit(_sync_git_url).password or ""
GITHUB_TOKEN = os.environ.get("GITHUB_TOKEN", "")
GITHUB_DOWNLOAD_PROXIES = [
    p.strip()
    for p in os.environ.get("GITHUB_DOWNLOAD_PROXY", "").split(",")
    if p.strip()
]
RELEASE_FILTER = os.environ.get("RELEASE_FILTER", "")
KEEP_STABLE = int(os.environ.get("KEEP_STABLE", "3"))
MAX_ATTACH = 100 * 1024 * 1024  # Gitee 个人/社区版单文件上限 100MB
GITEE_CAPACITY_BYTES = int(os.environ.get("GITEE_CAPACITY_BYTES", str(1024 * 1024 * 1024)))
GITEE_CAPACITY_MARGIN = int(os.environ.get("GITEE_CAPACITY_MARGIN", str(32 * 1024 * 1024)))
GITEE_APK_BUDGET = max(0, GITEE_CAPACITY_BYTES - GITEE_CAPACITY_MARGIN)

GITEE_API = f"https://gitee.com/api/v5/repos/{GITEE_OWNER}/{GITEE_REPO}"
GH_API = f"https://api.github.com/repos/{GH_REPO}"

TAG_RE = re.compile(r"^v(\d+)\.(\d+)\.(\d+)(?:-rc(\d+))?$")
RETRY_DELAYS = (2, 5, 10, 20)
RETRYABLE_HTTP = {408, 425, 429, 500, 502, 503, 504}


def parse_tag(tag: str) -> tuple | None:
    m = TAG_RE.match(tag)
    if not m:
        return None
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)), bool(m.group(4)))


def is_retryable_error(err: Exception) -> bool:
    if isinstance(err, urllib.error.HTTPError):
        return err.code in RETRYABLE_HTTP
    return isinstance(err, (
        urllib.error.URLError,
        TimeoutError,
        ConnectionError,
        ssl.SSLError,
        http.client.HTTPException,
    ))


def retry_delay(err: Exception, attempt: int) -> float:
    if isinstance(err, urllib.error.HTTPError):
        retry_after = (err.headers or {}).get("Retry-After", "").strip()
        if retry_after.isdigit():
            return min(float(retry_after), 60.0)
    return float(RETRY_DELAYS[min(attempt, len(RETRY_DELAYS) - 1)])


def http_json(url: str, payload: dict | None = None, method: str | None = None,
              headers: dict | None = None, timeout: int = 120,
              retries: int | None = None):
    hdrs = {"User-Agent": UA}
    if GITHUB_TOKEN and url.startswith(GH_API):
        hdrs["Authorization"] = f"Bearer {GITHUB_TOKEN}"
    if headers:
        hdrs.update(headers)
    effective_method = (method or ("POST" if payload is not None else "GET")).upper()
    if retries is None:
        # GET/DELETE 幂等，可安全重试；POST 创建 Release 不自动重试，避免响应丢失时重复创建。
        retries = len(RETRY_DELAYS) if effective_method in ("GET", "DELETE", "PATCH") else 0
    if payload is None:
        req = urllib.request.Request(url, headers=hdrs, method=method)
    else:
        req = urllib.request.Request(
            url,
            data=json.dumps(payload).encode(),
            headers={**hdrs, "Content-Type": "application/json"},
            method=method or "POST",
        )
    safe_target = urllib.parse.urlsplit(url).path
    for attempt in range(retries + 1):
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                body = resp.read().decode()
                if not body:
                    return None
                return json.loads(body)
        except Exception as err:
            if attempt >= retries or not is_retryable_error(err):
                raise
            delay = retry_delay(err, attempt)
            print(
                f"    请求失败（第 {attempt + 1} 次）：{err}，{delay:g} 秒后重试 "
                f"[{effective_method}] {safe_target}",
                flush=True,
            )
            time.sleep(delay)


def gitee_headers() -> dict:
    if GITEE_TOKEN:
        return {"Authorization": f"Bearer {GITEE_TOKEN}"}
    return {}


def gitee_get(path: str, params: dict | None = None):
    url = f"{GITEE_API}{path}"
    if params:
        url += "?" + urllib.parse.urlencode(params)
    return http_json(url, headers=gitee_headers(), timeout=60)


def gitee_post(path: str, payload: dict):
    return http_json(
        f"{GITEE_API}{path}",
        payload,
        headers=gitee_headers(),
    )


def gitee_patch(path: str, payload: dict):
    return http_json(
        f"{GITEE_API}{path}",
        payload,
        headers=gitee_headers(),
        method="PATCH",
    )


def gh_get(path: str):
    return http_json(f"{GH_API}{path}")


def download(url: str, dest: str, attempts: int = 3) -> bool:
    for attempt in range(attempts):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=300) as resp, open(dest, "wb") as f:
                shutil.copyfileobj(resp, f)
            return True
        except Exception as e:
            print(f"    下载失败（第 {attempt + 1} 次）：{e}")
            time.sleep(2 * (attempt + 1))
    return False


def download_asset(asset: dict, dest: str) -> bool:
    raw = asset.get("browser_download_url") or ""
    candidates = []
    for proxy in GITHUB_DOWNLOAD_PROXIES:
        if raw:
            candidates.append(proxy.rstrip("/") + "/" + raw)
    if raw:
        candidates.append(raw)
    for idx, url in enumerate(candidates):
        is_last = idx == len(candidates) - 1
        if download(url, dest, attempts=3 if is_last else 2):
            return True
        if not is_last:
            print("    切换下一个下载地址重试...")
    return False


def multipart_upload(release_id: int, path: str) -> bool:
    """Gitee 上传附件：POST attach_files，手拼 multipart/form-data（标准库，无第三方依赖）。"""
    fname = os.path.basename(path)
    boundary = uuid.uuid4().hex
    with open(path, "rb") as f:
        file_data = f.read()
    body = b"".join([
        f"--{boundary}\r\n".encode(),
        (
            f'Content-Disposition: form-data; name="file"; filename="{fname}"\r\n'
            "Content-Type: application/octet-stream\r\n\r\n"
        ).encode(),
        file_data,
        f"\r\n--{boundary}--\r\n".encode(),
    ])
    for attempt in range(3):
        try:
            url = f"{GITEE_API}/releases/{release_id}/attach_files"
            headers = {
                "User-Agent": UA,
                "Content-Type": f"multipart/form-data; boundary={boundary}",
                **gitee_headers(),
            }
            req = urllib.request.Request(url, data=body, method="POST", headers=headers)
            with urllib.request.urlopen(req, timeout=1800) as resp:
                resp.read()
            return True
        except Exception as e:
            print(f"    上传失败（第 {attempt + 1} 次）：{e}")
            time.sleep(2 * (attempt + 1))
    return False


def list_attachments(release_id: int) -> list:
    out = []
    page = 1
    while True:
        batch = gitee_get(f"/releases/{release_id}/attach_files", {"per_page": 100, "page": page})
        if not isinstance(batch, list):
            break
        out.extend(batch)
        if len(batch) < 100:
            break
        page += 1
    return out


def delete_attachment(release_id: int, attach_id: int) -> bool:
    try:
        http_json(
            f"{GITEE_API}/releases/{release_id}/attach_files/{attach_id}",
            method="DELETE",
            headers=gitee_headers(),
        )
        return True
    except Exception as e:
        print(f"    删除附件 {attach_id} 失败：{e}")
        return False


def is_apk_attachment(name: str) -> bool:
    return (name or "").lower().endswith(".apk")


def is_junk_attachment(name: str) -> bool:
    """历史遗留的重复附件：正文文件、重传前的带前缀副本、带双下划线的旧命名。"""
    low = (name or "").lower()
    if low.endswith(".md"):
        return True
    if low.startswith("_up_"):
        return True
    if "__" in (name or ""):
        return True
    return False


def prune_junk(release_id: int, tag: str, attachments: list | None = None) -> int:
    """清掉重复/无用附件，保留正式 APK 与源码包。"""
    if attachments is None:
        attachments = list_attachments(release_id)
    removed = 0
    for att in attachments:
        name = att.get("name") or ""
        if not is_junk_attachment(name):
            continue
        if delete_attachment(release_id, att["id"]):
            removed += 1
            print(f"  [清理] {tag} 删除重复附件 {name}")
    return removed


def list_gitee_releases() -> dict:
    out = {}
    page = 1
    while True:
        batch = gitee_get("/releases", {"per_page": 100, "page": page})
        if not isinstance(batch, list):
            raise RuntimeError(f"Gitee releases 列表返回异常: {batch}")
        for r in batch:
            out[r["tag_name"]] = r
        if len(batch) < 100:
            break
        page += 1
    return out


def derive_keep_set(releases: list) -> set:
    parsed = [(parse_tag(r["tag_name"]), r["tag_name"]) for r in releases]
    stable = sorted((p for p, _ in parsed if p and not p[3]), reverse=True)
    keep_main = {s[:3] for s in stable[:KEEP_STABLE]}
    return {t for p, t in parsed if p and not p[3] and p[:3] in keep_main}


def github_apk_assets(rel: dict) -> list:
    return [
        a for a in rel.get("assets", [])
        if is_apk_attachment(a.get("name", ""))
    ]


def release_apk_bytes(rel: dict) -> int:
    return sum(int(a.get("size") or 0) for a in github_apk_assets(rel))


def release_order_key(rel: dict) -> str:
    return rel.get("created_at") or rel.get("published_at") or ""


def select_capacity_releases(releases: list, budget: int) -> tuple[list, int, list]:
    """从最新版本向前选，直到再放一个完整版本会超出预算。

    返回 (选中的 Release 列表, 选中 APK 总字节, 被容量淘汰的旧 Release 列表)。
    不跳版本：一旦某个版本放不下，更早的版本全部淘汰，保证保留的是最新连续版本。
    """
    ordered = sorted(releases, key=release_order_key, reverse=True)
    selected = []
    used = 0
    for rel in ordered:
        need = release_apk_bytes(rel)
        if used + need > budget:
            break
        selected.append(rel)
        used += need
    dropped = ordered[len(selected):]
    return selected, used, dropped


def delete_release_apks(release_id: int, tag: str, attachments: list,
                        dry_run: bool = False) -> tuple[int, int, bool]:
    """整版删除某个 Gitee Release 的所有 APK 附件。

    返回 (删除数量, 释放字节数, 是否全部成功)。
    """
    count = 0
    freed = 0
    ok = True
    for att in attachments:
        name = att.get("name") or ""
        if not is_apk_attachment(name):
            continue
        size = int(att.get("size") or 0)
        if dry_run:
            print(f"  [容量清理] {tag} 将删除 APK {name}（{size / 1048576:.1f}MB）")
            count += 1
            freed += size
            continue
        if delete_attachment(release_id, att["id"]):
            print(f"  [容量清理] {tag} 删除 APK {name}（{size / 1048576:.1f}MB）")
            count += 1
            freed += size
        else:
            ok = False
    return count, freed, ok


def rollback_release_apks(release_id: int, tag: str) -> None:
    """上传失败时删掉该 Release 的全部 APK，避免留下半截版本。"""
    try:
        current = list_attachments(release_id)
    except Exception as e:
        print(f"  [回滚失败] {tag} 无法读取附件列表：{e}")
        return
    removed = 0
    for att in current:
        if is_apk_attachment(att.get("name") or "") and delete_attachment(release_id, att["id"]):
            removed += 1
    print(f"  [回滚] {tag} 已删除 {removed} 个 APK，避免留下不完整版本")


def main() -> int:
    dry_run = "--dry-run" in sys.argv
    sync_all = "--all" in sys.argv
    if not GITEE_TOKEN and not dry_run:
        print("错误：请通过环境变量提供 GITEE_TOKEN（Gitee 个人访问令牌）")
        return 1
    print(f"源: GitHub {GH_REPO} -> 目标: Gitee {GITEE_OWNER}/{GITEE_REPO}")
    print(
        f"容量预算: {GITEE_APK_BUDGET / 1048576:.1f}MiB "
        f"（Gitee 总容量 {GITEE_CAPACITY_BYTES / 1048576:.1f}MiB - "
        f"安全余量 {GITEE_CAPACITY_MARGIN / 1048576:.1f}MiB）"
    )

    try:
        gitee_get("")
    except Exception as e:
        print(f"错误：无法访问 Gitee 仓库 {GITEE_OWNER}/{GITEE_REPO}：{e}")
        return 1

    gh_releases = []
    page = 1
    while True:
        batch = gh_get(f"/releases?per_page=100&page={page}")
        if not isinstance(batch, list):
            raise RuntimeError(f"GitHub releases 列表返回异常: {batch}")
        gh_releases.extend(batch)
        if len(batch) < 100:
            break
        page += 1

    if sync_all:
        candidates = list(gh_releases)
        print("同步模式: 全部 Release（按 Gitee 容量自动保留最新完整版本）")
    elif RELEASE_FILTER:
        pattern = re.compile(RELEASE_FILTER)
        candidates = [r for r in gh_releases if pattern.match(r["tag_name"])]
        print(f"版本过滤（正则）: {RELEASE_FILTER}")
    else:
        keep = derive_keep_set(gh_releases)
        candidates = [r for r in gh_releases if r["tag_name"] in keep]
        print(f"保留策略: 仅最新 {KEEP_STABLE} 个正式版（不含 RC）")

    selected_gh, selected_bytes, dropped_gh = select_capacity_releases(
        candidates, GITEE_APK_BUDGET
    )
    selected_tags = {r["tag_name"] for r in selected_gh}
    candidate_tags = {r["tag_name"] for r in candidates}
    print(
        f"容量选择: 保留最新 {len(selected_gh)} 个完整版本，"
        f"APK 合计 {selected_bytes / 1048576:.1f}MiB"
    )
    if dropped_gh:
        print(f"容量淘汰: {len(dropped_gh)} 个更早版本（整版清理 APK，公告与源码包保留）")
        for rel in dropped_gh:
            print(
                f"  - {rel['tag_name']}（{release_apk_bytes(rel) / 1048576:.1f}MiB）"
            )

    gitee_releases = list_gitee_releases()
    print(f"Gitee 已有 {len(gitee_releases)} 个 Release")

    gitee_atts_by_tag = {}
    for tag, rel in gitee_releases.items():
        try:
            gitee_atts_by_tag[tag] = list_attachments(rel["id"])
        except Exception as e:
            print(f"错误：读取 Gitee {tag} 附件列表失败：{e}")
            return 1

    ok = skipped = failed = pruned = cleaned = 0
    cleanup_failed = False

    # 1) 先清理不在容量保留集合里的旧版本：整版删除其 APK（保留公告和源码包）。
    for tag, rel in gitee_releases.items():
        if tag in selected_tags:
            continue
        if not sync_all and tag not in candidate_tags:
            continue
        count, freed, cleanup_ok = delete_release_apks(
            rel["id"], tag, gitee_atts_by_tag[tag], dry_run=dry_run
        )
        cleaned += count
        if not cleanup_ok:
            cleanup_failed = True
            print(f"  [失败] {tag} 旧版本 APK 清理不完整，停止上传以避免超出容量")
        elif count:
            print(f"  [容量清理] {tag} 释放 {freed / 1048576:.1f}MiB")

    if cleanup_failed and not dry_run:
        print("旧版本清理失败，本次不上传，避免容量不足产生半截版本。")
        return 1

    # 2) 上传前预检最终容量：最终只保留选中版本的完整 APK + 其余非 APK 附件。
    non_apk_bytes = 0
    for atts in gitee_atts_by_tag.values():
        for att in atts:
            name = att.get("name") or ""
            if not is_apk_attachment(name):
                non_apk_bytes += int(att.get("size") or 0)
    # 已选且已完整存在的 APK 不会重复增加容量；选中但缺失的将补齐到完整大小。
    final_estimated = non_apk_bytes + selected_bytes
    print(
        f"最终预估: {final_estimated / 1048576:.1f}MiB / "
        f"预算 {GITEE_APK_BUDGET / 1048576:.1f}MiB"
    )
    if final_estimated > GITEE_APK_BUDGET:
        print("错误：最终容量仍超过预算，停止上传以避免产生半截版本。")
        return 1

    # 3) 逐个版本同步：该版本要么完整（所有 APK 都在），要么 0 个 APK。
    tmpdir = tempfile.mkdtemp(prefix="gitee-sync-")
    try:
        for rel in sorted(selected_gh, key=release_order_key):
            tag = rel["tag_name"]
            assets = github_apk_assets(rel)
            expected_names = {a["name"] for a in assets}
            print(f"\n[{tag}] 目标 {len(assets)} 个 APK")
            existing = gitee_releases.get(tag)
            release_id = None
            existing_apk_atts = []
            if existing is not None:
                release_id = existing.get("id")
                desired_name = rel.get("name") or f"Release {tag}"
                desired_body = rel.get("body") or ""
                if (
                    (existing.get("name") or "") != desired_name
                    or (existing.get("body") or "") != desired_body
                ):
                    if dry_run:
                        print(f"  [计划更新公告] {tag}")
                    else:
                        try:
                            gitee_patch(f"/releases/{release_id}", {
                                "tag_name": tag,
                                "name": desired_name,
                                "body": desired_body,
                                "prerelease": bool(rel.get("prerelease")),
                            })
                            print(f"  [更新公告] {tag}")
                            existing["name"] = desired_name
                            existing["body"] = desired_body
                        except Exception as e:
                            print(f"  [失败] 更新 {tag} 公告失败：{e}")
                            failed += 1
                            continue
                attachments = list_attachments(release_id) if not dry_run else gitee_atts_by_tag[tag]
                if not dry_run:
                    removed_junk = prune_junk(release_id, tag, attachments)
                    if removed_junk:
                        pruned += removed_junk
                        attachments = list_attachments(release_id)
                existing_apk_atts = [
                    a for a in attachments
                    if is_apk_attachment(a.get("name") or "")
                ]
                existing_names = {a.get("name") for a in existing_apk_atts}
                if existing_names == expected_names:
                    print(f"  [已存在] {tag} 全部 {len(assets)} 个 APK 完整")
                    skipped += len(assets)
                    continue
                print(
                    f"  [重建完整版本] {tag} 当前已有 {len(existing_names)}/{len(expected_names)} 个 APK，"
                    "先整版清掉现有 APK 再重传，避免半截"
                )
                if dry_run:
                    missing = sorted(expected_names - existing_names)
                    for name in missing:
                        print(f"  [计划上传] {name}")
                    continue
                delete_all_ok = True
                for att in existing_apk_atts:
                    if not delete_attachment(release_id, att["id"]):
                        delete_all_ok = False
                if not delete_all_ok:
                    print(f"  [失败] {tag} 旧 APK 清理失败，跳过该版本")
                    failed += 1
                    continue
            else:
                print(f"  [创建] {tag} ...")
                if dry_run:
                    for asset in assets:
                        print(f"  [计划创建并上传] {asset['name']}（{asset['size'] / 1048576:.1f}MB）")
                    continue
                try:
                    created = gitee_post("/releases", {
                        "tag_name": tag,
                        "name": rel.get("name") or f"Release {tag}",
                        "body": rel.get("body") or "",
                        "target_commitish": "main",
                    })
                    if isinstance(created, dict) and (
                        created.get("id") or created.get("tag_name")
                    ):
                        release_id = created.get("id")
                    else:
                        raise RuntimeError(f"创建返回异常: {created}")
                except Exception as e:
                    print(f"  错误：创建 Release 失败：{e}")
                    failed += 1
                    continue

            if release_id is None:
                print(f"  错误：缺少 release_id，无法上传附件：{tag}")
                failed += 1
                continue

            # 先把所有 APK 下载完，下载失败时尚未上传任何文件，不会产生半截版本。
            downloaded = []
            download_ok = True
            for asset in assets:
                name = asset["name"]
                size = int(asset.get("size") or 0)
                if size > MAX_ATTACH:
                    print(
                        f"  [失败] {name}（{size / 1048576:.1f}MB）超过 Gitee 单文件 "
                        f"{MAX_ATTACH // 1048576}MB 上限，整版不上传"
                    )
                    download_ok = False
                    break
                dest = os.path.join(tmpdir, f"{tag}-{name}")
                print(f"  下载 {name}（{size / 1048576:.1f}MB）...")
                if not download_asset(asset, dest):
                    print(f"  [失败] {name} 下载失败，整版不上传")
                    download_ok = False
                    break
                downloaded.append((asset, dest))
            if not download_ok:
                failed += 1
                for _, dest in downloaded:
                    if os.path.exists(dest):
                        os.remove(dest)
                continue

            uploaded_count = 0
            upload_ok = True
            for asset, dest in downloaded:
                name = asset["name"]
                if multipart_upload(release_id, dest):
                    print(f"  [成功] {name} -> Gitee Release {tag}")
                    uploaded_count += 1
                else:
                    print(f"  [失败] {name} 上传失败，回滚本版本已上传 APK")
                    upload_ok = False
                    break
                os.remove(dest)
            for _, dest in downloaded:
                if os.path.exists(dest):
                    os.remove(dest)

            if not upload_ok:
                rollback_release_apks(release_id, tag)
                failed += 1
                continue

            # 上传后核验：附件集合必须与 GitHub 上该版本的 APK 完全一致。
            try:
                final_atts = list_attachments(release_id)
                final_names = {
                    a.get("name") for a in final_atts
                    if is_apk_attachment(a.get("name") or "")
                }
            except Exception as e:
                print(f"  [失败] {tag} 上传后校验附件失败：{e}")
                rollback_release_apks(release_id, tag)
                failed += 1
                continue
            if final_names != expected_names:
                print(
                    f"  [失败] {tag} 上传后 APK 不完整："
                    f"{len(final_names)}/{len(expected_names)}，执行回滚"
                )
                rollback_release_apks(release_id, tag)
                failed += 1
                continue
            ok += uploaded_count
    finally:
        shutil.rmtree(tmpdir, ignore_errors=True)

    print(
        f"\n完成：成功 {ok}，已存在跳过 {skipped}，清理旧版 APK {cleaned}，"
        f"清理杂项 {pruned}，失败 {failed}"
    )
    if dry_run:
        print("（dry-run：未实际修改 Gitee）")
    elif failed:
        print("有失败项，重跑本脚本即可续传（完整版本会跳过，半截版本会先清后重传）。")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())