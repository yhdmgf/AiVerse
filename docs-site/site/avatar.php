<?php
/**
 * avatar.php — 文档站关于页头像缓存代理。
 *
 * 浏览器只访问本站同源地址，由服务端向 GitHub 拉取最新头像并落盘缓存 1 天。
 * 国内无法直连 GitHub 也不影响页面：缓存过期后若回源失败，继续返回旧缓存；
 * 首次无缓存且回源失败时退回打包的 /assets/avatars/<login>.png。
 *
 * GET /avatar.php?u=<github-login>
 */
declare(strict_types=1);

const AVATAR_TTL = 86400;
const AVATAR_MAX_BYTES = 512 * 1024;

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') !== 'GET') {
    http_response_code(405);
    exit;
}

$login = isset($_GET['u']) ? (string) $_GET['u'] : '';
if (!preg_match('/^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$/', $login)) {
    http_response_code(404);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['error' => 'invalid login']);
    exit;
}

$cacheDir = '/var/cache/aiverse-avatars';
if (!is_dir($cacheDir)) {
    @mkdir($cacheDir, 0775, true);
}
if (!is_writable($cacheDir)) {
    $cacheDir = sys_get_temp_dir() . '/aiverse-avatars';
    @mkdir($cacheDir, 0775, true);
}
$cacheFile = $cacheDir . '/' . $login . '.png';
$fallback = __DIR__ . '/assets/avatars/' . $login . '.png';

function avatarFetch(string $login, string $target): bool
{
    $urls = [
        'https://github.com/' . rawurlencode($login) . '.png?size=256',
        'https://avatars.githubusercontent.com/' . rawurlencode($login) . '?size=256',
    ];
    foreach ($urls as $url) {
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_FOLLOWLOCATION => true,
            CURLOPT_MAXREDIRS => 4,
            CURLOPT_CONNECTTIMEOUT => 4,
            CURLOPT_TIMEOUT => 8,
            CURLOPT_USERAGENT => 'aiverse-docs-avatar/1.0',
            CURLOPT_HTTPHEADER => ['Accept: image/png,image/*;q=0.9,*/*;q=0.1'],
            CURLOPT_SSL_VERIFYPEER => true,
            CURLOPT_SSL_VERIFYHOST => 2,
        ]);
        $body = curl_exec($ch);
        $status = (int) curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
        $type = (string) curl_getinfo($ch, CURLINFO_CONTENT_TYPE);
        curl_close($ch);

        if ($status !== 200 || $body === false || $body === '' || strlen($body) > AVATAR_MAX_BYTES) {
            continue;
        }
        if (!preg_match('#^image/(png|jpeg|webp|gif)#i', $type)) {
            continue;
        }
        $info = @getimagesizefromstring($body);
        if (!is_array($info) || ($info[0] ?? 0) <= 0 || ($info[1] ?? 0) <= 0) {
            continue;
        }
        $tmp = $target . '.tmp.' . getmypid() . '.' . bin2hex(random_bytes(4));
        if (@file_put_contents($tmp, $body, LOCK_EX) !== strlen($body)) {
            @unlink($tmp);
            continue;
        }
        if (!@rename($tmp, $target)) {
            @unlink($tmp);
            continue;
        }
        @touch($target);
        return true;
    }
    return false;
}

$fresh = is_file($cacheFile) && (time() - (int) filemtime($cacheFile) < AVATAR_TTL);
if (!$fresh) {
    $lock = @fopen($cacheFile . '.lock', 'c');
    if ($lock) {
        @flock($lock, LOCK_EX);
    }
    clearstatcache(true, $cacheFile);
    $fresh = is_file($cacheFile) && (time() - (int) filemtime($cacheFile) < AVATAR_TTL);
    if (!$fresh) {
        avatarFetch($login, $cacheFile);
    }
    if ($lock) {
        @flock($lock, LOCK_UN);
        @fclose($lock);
    }
}

$serve = is_file($cacheFile) ? $cacheFile : (is_file($fallback) ? $fallback : null);
if ($serve === null) {
    http_response_code(404);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['error' => 'avatar not found']);
    exit;
}

$mime = 'image/png';
$info = @getimagesize($serve);
if (is_array($info) && !empty($info['mime'])) {
    $mime = (string) $info['mime'];
}
$etag = '"' . dechex((int) filemtime($serve)) . '-' . dechex((int) filesize($serve)) . '"';

header('Content-Type: ' . $mime);
header('Cache-Control: public, max-age=' . AVATAR_TTL);
header('ETag: ' . $etag);
if (($_SERVER['HTTP_IF_NONE_MATCH'] ?? '') === $etag) {
    http_response_code(304);
    exit;
}
header('Content-Length: ' . filesize($serve));
readfile($serve);