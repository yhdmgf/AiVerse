// AiCode 插件页面开发服务器：以 Vite 开发模式托管插件项目的 src/pages，供宿主 WebView 加载并热更新。
// 用法：node page-dev-server.mjs <项目目录> <首选端口>
// 监听成功后只在 stdout 打印一行 AICODE_PAGE_DEV_PORT=<端口>，其余日志走 stderr。
import { createRequire } from 'node:module';
import { readFileSync } from 'node:fs';
import path from 'node:path';

const [, , projectDirArg, preferredPortArg] = process.argv;
if (!projectDirArg || !/^\d+$/.test(preferredPortArg || '')) {
  console.error('用法: node page-dev-server.mjs <项目目录> <首选端口>');
  process.exit(1);
}

const projectDir = path.resolve(projectDirArg);
const preferredPort = Number(preferredPortArg);
const MAX_PORT_ATTEMPTS = 20;
const HOST = '127.0.0.1';

const projectRequire = createRequire(path.join(projectDir, 'package.json'));

function resolveFromProject(name) {
  try {
    return projectRequire.resolve(name);
  } catch (error) {
    console.error(
      `无法从项目 node_modules 解析 ${name}（${error?.message || error}），` +
        '请在插件项目目录执行 npm install'
    );
    process.exit(1);
  }
}

// 优先定位 package.json exports 里的 ESM 入口（Vite 的 CJS 入口不导出 createServer）。
function resolveEsmEntry(name) {
  const fallback = resolveFromProject(name);
  try {
    const pkgPath = projectRequire.resolve(`${name}/package.json`);
    const pkg = JSON.parse(readFileSync(pkgPath, 'utf8'));
    const target = pkg.exports?.['.']?.import;
    const file = typeof target === 'string' ? target : target?.default;
    if (!file) return fallback;
    return path.join(path.dirname(pkgPath), file);
  } catch {
    return fallback;
  }
}

const { createServer } = await import(resolveEsmEntry('vite'));
const { default: vue } = await import(resolveEsmEntry('@vitejs/plugin-vue'));

async function listenOn(port) {
  // Vue 与组件库均由插件项目依赖自行打包，开发模式同样从项目依赖解析 vue。
  const plugins = [vue()];
  const server = await createServer({
    configFile: false,
    root: path.join(projectDir, 'src/pages'),
    base: './',
    publicDir: false,
    logLevel: 'error',
    server: {
      host: HOST,
      port,
      strictPort: true,
      hmr: { host: HOST, port }
    },
    plugins
  });
  try {
    await server.listen();
  } catch (error) {
    await server.close();
    throw error;
  }
  return server;
}

let server = null;
let port = preferredPort;
for (let attempt = 0; attempt < MAX_PORT_ATTEMPTS; attempt += 1) {
  try {
    server = await listenOn(port);
    break;
  } catch (error) {
    if (error?.code === 'EADDRINUSE') {
      port += 1;
      continue;
    }
    console.error(`页面开发服务器启动失败: ${error?.message || error}`);
    process.exit(1);
  }
}
if (!server) {
  console.error(
    `页面开发服务器启动失败: 端口 ${preferredPort}-${port} 均被占用`
  );
  process.exit(1);
}

process.stdout.write(`AICODE_PAGE_DEV_PORT=${port}\n`);

let closing = false;
async function shutdown() {
  if (closing) return;
  closing = true;
  try {
    await server.close();
  } catch {
  }
  process.exit(0);
}
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
