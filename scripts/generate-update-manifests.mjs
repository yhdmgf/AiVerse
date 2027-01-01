#!/usr/bin/env node
/**
 * 发版流水线生成更新清单：
 *   update.json —— 最近 20 个已发布 Release 的完整清单，供 App 过滤通道与拼完整更新日志
 *   stable.json —— 最新 1 个正式版
 *   rc.json     —— 最新 1 个已发布版本（最新为正式版时即该正式版，否则为最新 RC）
 *
 * 生成的三个文件由 workflow 上传到对象存储，线上服务只读桶内静态文件。
 */
import fs from 'node:fs/promises';
import path from 'node:path';

const REPO = 'yhdmgf/AiVerse';
const GITHUB_API = `https://api.github.com/repos/${REPO}/releases?per_page=20`;
const GITHUB_ASSET_PREFIX = `https://github.com/${REPO}/releases/download/`;
const MIRROR_URL_TEMPLATE = 'https://gitcode.com/aiverse/aiverse/releases/download/{v}/{name}';
const OUT_DIR = process.argv[2] || 'dist/manifests';

function githubAssetUrl(tag, name) {
  return `${GITHUB_ASSET_PREFIX}${encodeURIComponent(tag)}/${encodeURIComponent(name)}`;
}

function expandTemplate(template, vars) {
  const lookup = (key) => (key in vars ? vars[key] : undefined);
  return template
    .replace(/\$\{([A-Za-z_][A-Za-z0-9_]*)\}/g, (m, k) => lookup(k) ?? m)
    .replace(/\$([A-Za-z_][A-Za-z0-9_]*)/g, (m, k) => lookup(k) ?? m)
    .replace(/\{([A-Za-z_][A-Za-z0-9_]*)\}/g, (m, k) => lookup(k) ?? m);
}

function mirrorAssetUrl(tag, name) {
  return expandTemplate(MIRROR_URL_TEMPLATE, {
    v: tag,
    tag,
    version: tag.replace(/^v/i, ''),
    name,
  });
}

function isPreviewRelease(release) {
  const tag = String(release?.tag_name || '');
  return !!release?.prerelease || /-rc/i.test(tag);
}

function cleanManifest(releases) {
  if (!Array.isArray(releases)) throw new Error('GitHub releases is not an array');
  return releases
    .filter((r) => r && r.tag_name && !r.draft)
    .map((r) => {
      const tag = r.tag_name || '';
      const publishedAt = r.published_at ?? r.created_at ?? null;
      return {
        tag_name: tag,
        name: r.name ?? null,
        body: r.body ?? '',
        prerelease: isPreviewRelease(r),
        draft: false,
        published_at: publishedAt,
        assets: (r.assets || [])
          .filter((a) => /\.apk$/i.test(a.name || ''))
          .map((a) => ({
            name: a.name,
            size: a.size ?? 0,
            digest: a.digest ?? null,
            content_type: a.content_type ?? null,
            browser_download_url: githubAssetUrl(tag, a.name),
            mirror_download_url: mirrorAssetUrl(tag, a.name),
          })),
      };
    })
    .sort((a, b) => String(b.published_at || '').localeCompare(String(a.published_at || '')));
}

function buildManifests(releases) {
  const latest = releases[0] || null;
  const latestStable = releases.find((r) => !isPreviewRelease(r)) || null;
  return {
    stable: latestStable ? [latestStable] : [],
    preview: latest ? [latest] : [],
  };
}

const token = process.env.GITHUB_TOKEN || process.env.GH_TOKEN;
if (!token) throw new Error('GITHUB_TOKEN is required');

const res = await fetch(GITHUB_API, {
  headers: {
    accept: 'application/vnd.github+json',
    'user-agent': 'aiverse-release-pipeline (+https://aivapp.cn)',
    'x-github-api-version': '2022-11-28',
    authorization: `Bearer ${token}`,
  },
  signal: AbortSignal.timeout(15000),
});
if (!res.ok) throw new Error(`GitHub API ${res.status}`);

const manifest = cleanManifest(await res.json());
if (!manifest.length) throw new Error('empty release manifest');
const built = buildManifests(manifest);

await fs.mkdir(OUT_DIR, { recursive: true });
await Promise.all([
  fs.writeFile(path.join(OUT_DIR, 'update.json'), JSON.stringify(manifest)),
  fs.writeFile(path.join(OUT_DIR, 'stable.json'), JSON.stringify(built.stable)),
  fs.writeFile(path.join(OUT_DIR, 'rc.json'), JSON.stringify(built.preview)),
]);

console.log(
  `generated update manifests: releases=${manifest.length}, stable=${built.stable.length}, rc=${built.preview.length}, dir=${OUT_DIR}`,
);
