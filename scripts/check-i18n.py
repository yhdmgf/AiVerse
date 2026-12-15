#!/usr/bin/env python3
"""中英文对账脚本。

项目有两处硬规则要求中英双语同时存在（见 CLAUDE.md 三·文案双语 / 七·文档目录约定）：

1. 用户可见文案：`values/strings.xml`（中文）与 `values-en/strings.xml`（英文）的 key 必须一一对应；
2. 用户文档：`docs-site/docs/**`（中文）与 `docs-site/docs/en/**`（英文）必须按相对路径成对存在。

人工维护时最容易漏的就是“改了中文忘了英文”，漏了不会报错、只会让另一语言悄悄少一截。
本脚本把这两条变成秒级门禁：缺一项即退出码 1，并列出具体是哪个 key / 哪个页面。

用法：python3 scripts/check-i18n.py   （退出码 0 = 通过，1 = 有缺口）
"""

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

STRINGS_ZH = "app/src/main/res/values/strings.xml"
STRINGS_EN = "app/src/main/res/values-en/strings.xml"
DOCS_ROOT = "docs-site/docs"
DOCS_EN_PREFIX = "en"

# 允许存在的单向页面（确实不需要翻译的，加在这里并写明原因）
DOCS_PAIR_EXEMPT = set()

KEY_PATTERN = re.compile(r'<(?:string|plurals|string-array)\s+name="([^"]+)"')

errors = []
notes = []


def read(path):
    with open(os.path.join(ROOT, path), encoding="utf-8", errors="replace") as f:
        return f.read()


def string_keys(path):
    return set(KEY_PATTERN.findall(read(path)))


def doc_pages():
    """返回 (中文页相对路径集合, 英文页相对路径集合)，路径统一用 / 分隔且不含 en/ 前缀。"""
    base = os.path.join(ROOT, DOCS_ROOT)
    zh, en = set(), set()
    for dirpath, _, filenames in os.walk(base):
        if "node_modules" in dirpath:
            continue
        for name in filenames:
            if not name.endswith(".md"):
                continue
            rel = os.path.relpath(os.path.join(dirpath, name), base).replace(os.sep, "/")
            if rel.startswith(DOCS_EN_PREFIX + "/"):
                en.add(rel[len(DOCS_EN_PREFIX) + 1:])
            else:
                zh.add(rel)
    return zh, en


def report(title, missing, extra, hint):
    if missing:
        errors.append("%s 缺少英文/对应项 %d 个：%s" % (title, len(missing), "、".join(sorted(missing)[:20])))
    if extra:
        errors.append("%s 多出无中文/无对应项 %d 个：%s" % (title, len(extra), "、".join(sorted(extra)[:20])))
    if missing or extra:
        errors.append("  ↳ " + hint)


# ---------- 文案 key 对账 ----------
zh_keys = string_keys(STRINGS_ZH)
en_keys = string_keys(STRINGS_EN)
report(
    "strings.xml",
    zh_keys - en_keys,
    en_keys - zh_keys,
    "values/strings.xml 与 values-en/strings.xml 必须成对，补齐缺的一侧后再提交。",
)
notes.append("文案 key：中文 %d 条、英文 %d 条" % (len(zh_keys), len(en_keys)))

# ---------- 文档页面配对 ----------
zh_pages, en_pages = doc_pages()
missing_en = {p for p in zh_pages - en_pages if p not in DOCS_PAIR_EXEMPT}
missing_zh = en_pages - zh_pages
report(
    "docs-site 文档",
    missing_en,
    missing_zh,
    "中文页 docs-site/docs/x.md 需要对应的 docs-site/docs/en/x.md（反之亦然），"
    "新增页面还要同步 .vitepress/config.ts 侧栏与 overview 索引。",
)
notes.append("文档页：中文 %d 篇、英文 %d 篇" % (len(zh_pages), len(en_pages)))

# ---------- 输出 ----------
if errors:
    print("[FAIL] 中英文对账未通过：")
    for e in errors:
        print("  - %s" % e)
    sys.exit(1)
print("[OK] 中英文对账通过")
for n in notes:
    print("  - %s" % n)