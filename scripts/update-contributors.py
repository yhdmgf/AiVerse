#!/usr/bin/env python3
"""Regenerate the contributor credits from this repository's own history.

The wall is drawn from a JSON snapshot. Nothing in it is typed by hand, so the credits track the
repository instead of drifting away from it: a new contributor appears, an existing one gains
commits and areas, all by running this and committing the result. The GitHub Action runs it on a
schedule, which is what keeps the wall current without anybody thinking about it.

    python scripts/update-contributors.py             regenerate the snapshot
    python scripts/update-contributors.py --check     fail if it is out of date (for CI)
    python scripts/update-contributors.py --no-network   keep known accounts, fetch nothing

What is derived, and from where:

  commits      `git log` over authored commits reachable from HEAD, grouped by the commit
               author name (the username recorded when committing), including merge commits so
               the number matches GitHub's contributor count. Multiple emails used under the same
               author name are folded into that person. Only HEAD: an author whose work sits on
               another branch is not credited for something this app does not contain, and
               counting every ref would double-count what a fork shares with its upstream.
  areas        the paths each person's commits touched, so a badge is a fact and not a guess.
  account      the GitHub account behind one of the person's commit emails, asked of the API,
               including its current display name for the wall. Where no email is tied to an
               account there is no photo and the wall draws the person's initial.

Unlike the project this was ported from there is no language dimension: AiVerse ships in two
languages maintained directly in the tree rather than through a translation platform, so there is
no translator population to credit and no `values-<lang>` signal worth reading off the paths.

Everyone with a commit in HEAD is included, however few. The commit author name is the identity:
the same username with several emails is one person, and different usernames stay separate.

Pictures are not carried in the app: the snapshot points at each account's avatar on GitHub, and
the app fetches and caches them itself. So this needs no image library, and the repository grows
no binary.

Requires: git; `gh` (authenticated) only to resolve accounts.
"""

from __future__ import annotations

import argparse
import collections
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request
import urllib.parse

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA_ROOT = os.path.join(REPO_ROOT, "data")
OUTPUT = os.path.join(DATA_ROOT, "contributors.json")

# Accounts that commit here but are not people: release automation and the translation import.
EXCLUDED_EMAILS = {
    "github-actions[bot]@users.noreply.github.com",
    "41898282+github-actions[bot]@users.noreply.github.com",
    "noreply@weblate.org",
    "noreply@anthropic.com",
}
EXCLUDED_NAMES = re.compile(r"\[bot\]|^weblate$|^anonymous$|^github-actions", re.IGNORECASE)

# Handles that cannot be derived from the commit email, because the email is not attached to the
# account. Checked against GitHub by hand; without them the wall would either open a stranger's
# profile or show an initial for someone who does have an account.
LOGIN_OVERRIDES = {
    "yhdmgf": "yhdmgf",
    "aiverse-app": "aiverse-app",
}

# Order matters: the first area that matches wins. Kept in sync with the Kotlin ContributorArea.
AREA_ORDER = ["APP", "CORE", "TERMINAL", "EDITOR", "GIT", "PLUGIN", "UI", "DOCS"]

# Every domain the wall can draw a badge for - the Kotlin ContributorArea enum. A hand-entered
# contributor may name any of these directly, including the ones no commit path maps to (BUILD,
# ISSUE), so this is deliberately wider than AREA_ORDER, which only ranks the domains that path
# matching can produce.
VALID_AREA_KEYS = frozenset(
    ["APP", "BUILD", "DOCS", "ISSUE", "TERMINAL", "PLUGIN", "GIT",
     "EDITOR", "UI", "CORE"]
)


def area_rank(area: str) -> int:
    """Where a domain sits in the wall's fixed order, whatever produced it.

    AREA_ORDER ranks the domains path matching can reach; a hand-entered area may name one it
    cannot (BUILD, ISSUE). Those sort after the known ones rather than raising.
    """
    if area in AREA_ORDER:
        return AREA_ORDER.index(area)
    return len(AREA_ORDER) + sorted(VALID_AREA_KEYS - set(AREA_ORDER)).index(area)


# Paths under the Java source root, written relative to `com/aiverse/`. Prefixes, not substrings,
# so a sibling that merely contains the same letters does not steal the badge.
FEATURE_AREAS = {
    "feature/terminal": "TERMINAL",
    "feature/workspace": "CORE",
    "feature/editor": "EDITOR",
    "feature/git": "GIT",
    "feature/plugins": "PLUGIN",
    "feature/settings": "UI",
    "feature/onboarding": "UI",
    "feature/agreement": "UI",
    "feature/browser": "UI",
    "feature/search": "UI",
    "feature/web": "UI",
}

# Everything else that is a real feature module but has no dedicated badge: they fold into APP so
# their authors are still credited, rather than dropped because the enum has no slot for them.
APP_FALLBACK_FEATURES = ("feature/",)

# Generated data and the automation that produces it are not a contribution domain, and neither
# are the release workflows: they are outputs, and crediting them would put a bot on the wall.
EXCLUDED_PREFIXES = (
    ".github/",
    "scripts/",
    "ci/",
    "tmp/",
    "build/",
    "data/",
)

# Module roots that are terminal work even though they sit outside the `app/` source tree.
TERMINAL_MODULES = ("terminal-emulator/", "terminal-view/")


def area_of(path: str) -> str | None:
    lowered = path.lower()
    name = lowered.rsplit("/", 1)[-1]

    # Nothing here is part of the app: automation, scratch trees, and generated data.
    if lowered.startswith(EXCLUDED_PREFIXES):
        return None

    # Documentation first, so a README beside a feature does not read as app work.
    if lowered.startswith("docs-site/") or lowered.startswith("docs/") or name.endswith(".md"):
        return "DOCS"

    # Build plumbing is core infrastructure rather than any one feature.
    if (name.endswith(".gradle") or name.endswith(".gradle.kts") or name == "settings.gradle"
            or name.startswith("gradlew") or lowered.startswith("gradle/")):
        return "CORE"

    # Terminal ships as three modules: two standalone and one inside the app.
    if lowered.startswith(TERMINAL_MODULES):
        return "TERMINAL"
    if "/feature/web/" in lowered or lowered.startswith("web-ui/"):
        return "UI"
    # `plugins/` at the root is the plugin SDK and its samples; feature/plugins is the app side.
    if lowered.startswith("plugins/") or "/feature/plugins/" in lowered:
        return "PLUGIN"

    source_root = "app/src/main/java/com/aiverse/"
    if lowered.startswith(source_root):
        relative = lowered[len(source_root):]
        if relative.startswith("core/"):
            return "CORE"
        for prefix, area in FEATURE_AREAS.items():
            if relative.startswith(prefix):
                return area
        if relative.startswith("feature/"):
            return "APP"
        return "APP"

    # The app module outside its Java tree: resources, manifest, and the like.
    if lowered.startswith("app/"):
        return "APP"

    return None


def git_history() -> tuple[collections.Counter, dict[str, set[str]], dict[str, collections.Counter]]:
    """Every commit author username in HEAD, with their emails and the areas their commits touched."""
    out = subprocess.run(
        ["git", "-C", REPO_ROOT, "log", "--format=__A__%ae\t%an", "--name-only",
         "HEAD"],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    ).stdout

    commits: collections.Counter = collections.Counter()
    emails: dict[str, set[str]] = collections.defaultdict(set)
    areas: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)

    current = None
    for line in out.splitlines():
        if line.startswith("__A__"):
            _, _, rest = line.partition("__A__")
            address, _, author = rest.partition("\t")
            email = address.strip().lower()
            name = author.strip() or address.strip()
            if not name or email in EXCLUDED_EMAILS or EXCLUDED_NAMES.search(name):
                current = None
                continue
            current = name
            commits[current] += 1
            if email:
                emails[current].add(email)
        elif line.strip() and current:
            path = line.strip()
            area = area_of(path)
            if area:
                areas[current][area] += 1
    return commits, emails, areas


def resolve_account(email: str, remote: str) -> tuple[str | None, str | None]:
    """Which GitHub account, and which picture, this commit email belongs to.

    Security: parses JSON natively instead of using --jq, avoiding shell injection if an email
    contains characters that could be interpreted as jq expressions.
    """
    if shutil.which("gh") is None:
        return None, None
    query = urllib.parse.quote(email, safe="")
    result = subprocess.run(
        ["gh", "api", f"repos/{remote}/commits?author={query}&per_page=1"],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    try:
        payload = json.loads(result.stdout)
        if not payload:
            return None, None
        author = payload[0].get("author") or {}
        login = author.get("login")
        avatar_url = author.get("avatar_url")
        return login, avatar_url
    except (json.JSONDecodeError, IndexError, KeyError, TypeError):
        return None, None


def resolve_profile(login: str) -> tuple[bool, str | None, str | None]:
    """The display name and avatar URL a GitHub account has now.

    People rename themselves to something they would rather be called; the commit author name is
    frozen whenever that happened, so it lags behind. Read fresh off the account each run so the
    wall follows along. The boolean distinguishes a successful lookup with no display name from a
    failed request, so callers can keep a previously known name when the API is unavailable.
    """
    if shutil.which("gh") is None:
        return False, None, None
    result = subprocess.run(
        ["gh", "api", f"users/{urllib.parse.quote(login, safe='')}"],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    try:
        payload = json.loads(result.stdout)
        if not isinstance(payload, dict) or payload.get("login") is None:
            return False, None, None
        name = payload.get("name")
        avatar = payload.get("avatar_url")
        return (
            True,
            name.strip() if isinstance(name, str) and name.strip() else None,
            avatar.strip() if isinstance(avatar, str) and avatar.strip() else None,
        )
    except (json.JSONDecodeError, AttributeError, TypeError):
        return False, None, None


def remote_slug() -> str:
    url = subprocess.run(
        ["git", "-C", REPO_ROOT, "remote", "get-url", "origin"],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    ).stdout.strip()
    match = re.search(r"github\.com[:/](.+?)(?:\.git)?$", url)
    return match.group(1) if match else "yhdmgf/AiVerse"


def known_accounts(path: str = "") -> dict[str, tuple[str | None, str | None, str | None]]:
    """Accounts already recorded in the snapshot, so a run without the network changes nothing."""
    snapshot = path or OUTPUT
    if not os.path.isfile(snapshot):
        return {}
    try:
        with open(snapshot, encoding="utf-8") as handle:
            payload = json.load(handle)
    except (OSError, ValueError):
        return {}
    found = {}
    for entry in payload.get("contributors", []):
        key = entry.get("login") or entry.get("name")
        if key:
            found[key] = (
                entry.get("login"),
                entry.get("avatarUrl"),
                entry.get("name"),
            )
    return found


def build(network: bool, remote: str, known_path: str = "") -> dict:
    commits, emails, areas = git_history()
    known = known_accounts(known_path)

    people = []
    for name, total in commits.items():
        touched = areas.get(name, {})
        ranked = sorted(touched, key=lambda key: (-touched[key], AREA_ORDER.index(key)))
        # Three badges is what fits on one row of the card.
        people.append({
            "name": name,
            "login": None,
            "avatarUrl": None,
            "commits": total,
            "areas": ranked[:3],
            "_emails": sorted(emails.get(name, ())),
        })

    people.sort(key=lambda p: (-p["commits"], p["name"]))

    for person in people:
        # Resolve the GitHub account for the avatar and profile link, then read the display name
        # from that account. Commit author names are frozen when someone renames their profile, so
        # they stay the identity key but are not necessarily how the person wants to be shown.
        login = LOGIN_OVERRIDES.get(person["name"])
        avatar_url = None
        if login is None:
            for email in person["_emails"]:
                if network:
                    login, avatar_url = resolve_account(email, remote)
                    if login:
                        break

        cached = known.get(login, (None, None, None)) if login else (None, None, None)
        fresh_avatar = None
        if login and network:
            resolved, fresh_name, fresh_avatar = resolve_profile(login)
            display_name = fresh_name if resolved else cached[2]
        else:
            display_name = cached[2]
        person["name"] = display_name or person["name"]
        person["login"] = login
        # Prefer GitHub's own avatar URL (the numeric avatars.githubusercontent.com/u/<id>?v=4
        # form) so every account in the snapshot uses the same URL shape.
        person["avatarUrl"] = (
            fresh_avatar
            or avatar_url
            or cached[1]
            or (f"https://github.com/{login}.png?size=256" if login else None)
        )
        # A note is only ever hand-entered (see --extra); a counted contributor has none to show.
        person["note"] = None
        person.pop("_emails")

    return {
        "generated": subprocess.run(
            ["git", "-C", REPO_ROOT, "log", "-1", "--format=%cs", "HEAD"],
            capture_output=True, text=True, encoding="utf-8", errors="replace",
        ).stdout.strip(),
        "contributors": people,
    }


def merge_extra(people: list[dict], extra: list[dict]) -> list[dict]:
    """Fold hand-entered contributors into the ones read off the history.

    A schedule can only ever credit what a commit records, but someone may have earned a place on
    the wall without one - a design, a translation pass, a decision. A manual run names them here,
    and they are merged rather than appended so a hand-entered entry and a counted one for the same
    account become a single face on the wall, not two.

    Each entry is matched on its name, the same commit author identity the wall counts by. A match
    adds the commits and unions the areas; the display name and the note are the hand-entered ones,
    since the person typing them is saying how they want to be shown and what they did. An entry for
    nobody counted is added outright. Returns the list re-sorted the way the wall reads it.
    """
    for entry in extra:
        if not isinstance(entry, dict):
            continue
        name = str(entry.get("name") or "").strip()
        if not name:
            continue
        login = str(entry.get("login") or "").strip() or None
        note = str(entry.get("note") or "").strip() or None
        try:
            commits = int(entry.get("commits") or 0)
        except (TypeError, ValueError):
            commits = 0
        raw_areas = entry.get("areas")
        areas = [a for a in raw_areas if isinstance(a, str) and a in VALID_AREA_KEYS] \
            if isinstance(raw_areas, list) else []
        # A pinned entry states the badges exactly, so they replace whatever the history derived
        # rather than piling onto it. A hand-typed --extra entry still unions, so naming one more
        # domain adds it without erasing the ones the commits earned.
        override_areas = entry.get("pinned") is True

        existing = next((p for p in people if p["name"] == name), None)
        if existing is not None:
            existing["commits"] += commits
            if override_areas:
                existing["areas"] = sorted(set(areas), key=area_rank)[:3]
            else:
                union = dict.fromkeys(existing["areas"] + areas)
                existing["areas"] = sorted(union, key=area_rank)[:3]
            existing["name"] = name
            existing["note"] = note
            existing["avatarUrl"] = existing["avatarUrl"] or (
                f"https://github.com/{login}.png?size=256" if login else None
            )
            continue

        people.append({
            "name": name,
            "login": login,
            "avatarUrl": f"https://github.com/{login}.png?size=256" if login else None,
            "commits": commits,
            "areas": sorted(set(areas), key=area_rank)[:3],
            "note": note,
        })

    return sorted(people, key=lambda p: (-p["commits"], p["name"]))


def load_prev_snapshot(path: str) -> list[dict]:
    """Read the previous published snapshot off disk.

    The caller passes the last-published contributors.json (the workflow dumps it off the data
    branch). Any read or parse failure degrades to an empty list, so a first run or a missing
    file still succeeds - there is simply nothing carried forward yet.
    """
    if not path or not os.path.isfile(path):
        return []
    try:
        payload = json.loads(open(path, encoding="utf-8").read())
    except (OSError, json.JSONDecodeError):
        return []
    contributors = payload.get("contributors") if isinstance(payload, dict) else None
    if not isinstance(contributors, list):
        return []
    return [entry for entry in contributors if isinstance(entry, dict)]


def identity_key(person: dict) -> str | None:
    """The stable handle a contributor is matched on across runs.

    The commit author name is the identity, so several names sharing one GitHub account stay
    separate people. Login is only a fallback for a hand-added entry that has no name. A blank
    key matches nothing and is dropped rather than colliding every unnamed entry onto one key.
    """
    name = str(person.get("name") or "").strip()
    if name:
        return name
    login = str(person.get("login") or "").strip()
    return login or None


def carry_forward_all(people: list[dict], prev: list[dict]) -> list[dict]:
    """Never drop anyone who was on the last published wall.

    The wall is recomputed from the commit history every run, which is right for commits but
    wrong for a person whose contribution left no commit - drop them once and a scheduled fire
    erases them for good. So the previous snapshot is folded back in: anyone still counted this
    run keeps the freshly computed commits and areas, and anyone who fell out of the history is
    carried over verbatim. The wall only ever grows or refreshes, never shrinks.
    """
    if not prev:
        return people
    by_key: dict[str, dict] = {}
    fresh_logins: set[str] = set()
    for person in people:
        key = identity_key(person)
        if key:
            by_key[key] = person
        login = str(person.get("login") or "").strip()
        if login:
            fresh_logins.add(login)
    for old in prev:
        key = identity_key(old)
        if not key or key in by_key:
            continue
        # A previous snapshot stored the GitHub display name (e.g. Cherish_Meng) for an entry
        # that is now keyed by the commit author name (liulei92); match that old face by account
        # and drop it instead of keeping a duplicate under the old display name.
        login = str(old.get("login") or "").strip()
        if login and login in fresh_logins:
            continue
        by_key[key] = old
    return sorted(by_key.values(), key=lambda p: (-p["commits"], p["name"]))


def render(payload: dict) -> str:
    # Indented and newline-terminated so the diff of a refresh is readable in review.
    return json.dumps(payload, ensure_ascii=False, indent=2) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true",
                        help="exit non-zero if the snapshot is out of date")
    parser.add_argument("--no-network", action="store_true",
                        help="do not ask GitHub or download avatars")
    parser.add_argument("--out", default=OUTPUT, help="where to write the snapshot")
    parser.add_argument("--extra", default="",
                        help="a JSON array of hand-entered contributors to merge in")
    parser.add_argument("--prev", default="",
                        help="path to the previous published snapshot, JSON; nobody on it is ever dropped")
    args = parser.parse_args()

    # A hand-entered list arrives as a JSON string. Parse it natively rather than through a shell,
    # and treat an empty or malformed one as "nobody extra" - a scheduled run passes nothing and
    # must still run, and a typo in a manual run should not take the whole snapshot down.
    extra: list[dict] = []
    if args.extra.strip():
        try:
            parsed = json.loads(args.extra)
        except json.JSONDecodeError:
            print("Ignoring --extra: it is not valid JSON.", file=sys.stderr)
            parsed = []
        if isinstance(parsed, list):
            extra = parsed

    payload = build(
        network=not (args.no_network or args.check),
        remote=remote_slug(),
        known_path=args.prev,
    )
    payload["contributors"] = merge_extra(payload["contributors"], extra)
    # Never drop anyone: fold the previous published snapshot back in, so a person whose
    # contribution left no commit (or who simply has not committed lately) stays on the wall.
    # Read off disk (--prev, dumped from the data branch) rather than over the network, so no
    # CDN cache can serve a stale copy and silently erase somebody.
    payload["contributors"] = carry_forward_all(
        payload["contributors"], load_prev_snapshot(args.prev)
    )
    content = render(payload)

    if args.check:
        current = open(args.out, encoding="utf-8").read() if os.path.isfile(args.out) else ""
        if current != content:
            print("Contributor credits are out of date. Run: python scripts/update-contributors.py",
                  file=sys.stderr)
            return 1
        print("Contributor credits are up to date.")
        return 0

    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(content)

    total = len(json.loads(content)["contributors"])
    print(f"Wrote {os.path.relpath(args.out, REPO_ROOT)} with {total} contributors")
    return 0


if __name__ == "__main__":
    sys.exit(main())
