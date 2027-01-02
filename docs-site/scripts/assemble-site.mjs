// 把仓库 docs-site/site 下的新官网静态页、状态页与资源叠加到 VitePress 构建产物，
// 生成无尾斜杠目录入口，并为 app.js 生成内容哈希文件名，保证从仓库直接构建可复现线上站点。
import { copyFileSync, cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const siteDir = join(here, '..', 'site')
const distDir = join(here, '..', '.vitepress', 'dist')

if (!existsSync(distDir)) throw new Error('构建产物不存在: ' + distDir)
if (!existsSync(siteDir)) throw new Error('静态站点目录不存在: ' + siteDir)

// 1) 叠加新官网静态页、资源、状态页、徽章（覆盖 VitePress 生成的同名旧页面）
cpSync(siteDir, distDir, { recursive: true, force: true })

// 2) app.js 按内容哈希输出，避免 CDN 忽略查询串命中旧脚本
const appSrc = join(distDir, 'assets', 'app.js')
const appHash = createHash('sha1').update(readFileSync(appSrc)).digest('hex').slice(0, 10)
const appHashed = join(distDir, 'assets', `app.${appHash}.js`)
copyFileSync(appSrc, appHashed)
rmSync(appSrc)

// style.css 同样按内容哈希输出，避免长期缓存；保留原名文件给旧页面兜底
const styleSrc = join(distDir, 'assets', 'style.css')
const styleHash = createHash('sha1').update(readFileSync(styleSrc)).digest('hex').slice(0, 10)
copyFileSync(styleSrc, join(distDir, 'assets', `style.${styleHash}.css`))


const staticPages = [
  'index.html', 'about.html', 'guide.html', 'download.html', 'release.html', 'share.html',
  'en/index.html', 'en/about.html', 'en/guide.html', 'en/download.html', 'en/release.html', 'en/share.html'
]
for (const rel of staticPages) {
  const p = join(distDir, rel)
  let html = readFileSync(p, 'utf8')
  html = html.replaceAll('/assets/app.js', `/assets/app.${appHash}.js`)
  html = html.replaceAll('/assets/style.css', `/assets/style.${styleHash}.css`)
  writeFileSync(p, html)
}

// 3) 无尾斜杠目录入口（/about、/guide、/download、/en/about 等）
const cleanRoutes = ['about', 'guide', 'download', 'release', 'share', 'en/about', 'en/guide', 'en/download', 'en/release', 'en/share']
for (const route of cleanRoutes) {
  const src = join(distDir, `${route}.html`)
  const out = join(distDir, route, 'index.html')
  mkdirSync(dirname(out), { recursive: true })
  let html = readFileSync(src)
  writeFileSync(out, html)
}

console.log(`assemble-site: 已叠加官网静态页，app.${appHash}.js，style.${styleHash}.css，生成 ${cleanRoutes.length} 个目录入口`)
