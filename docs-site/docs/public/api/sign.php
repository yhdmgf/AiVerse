<?php
/**
 * sign.php — APK 下载签发端（CDN 阿里云 TypeA URL 鉴权）。
 *
 * 前端 GET /sign?file=<文件名>：校验桶内对象存在后，用主密钥生成带时效的
 * CDN 签名临时下载链接（dl.aivapp.cn），并回传 md5/sha256/size 校验值。
 * 安全：主密钥存 web 根之外，绝不进前端；file 仅允许安全单段 .apk 文件名，防穿越。
 */

declare(strict_types=1);

require '/opt/aiverse-store/s3_lib.php';

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
// 同源（www → api 跨子域）：允许 www.aivapp.cn 前端读取响应
header('Access-Control-Allow-Origin: https://www.aivapp.cn');
header('Vary: Origin');

// ---- 仅允许站内前端调用：Referer 必须是本站域，且带前端标记头，防止被裸链刷 ----
$refHost = parse_url((string)($_SERVER['HTTP_REFERER'] ?? ''), PHP_URL_HOST) ?: '';
if (!preg_match('#^(www\.)?aivapp\.cn$#i', $refHost)) {
    http_response_code(403);
    echo json_encode(['error' => 'referer required']);
    exit;
}
if (strtolower((string)($_SERVER['HTTP_X_AIVERSE_CLIENT'] ?? '')) !== 'web') {
    http_response_code(403);
    echo json_encode(['error' => 'client header required']);
    exit;
}

$TTL = 600; // 签名有效期 10 分钟

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') !== 'GET') {
    http_response_code(405);
    echo json_encode(['error' => 'method not allowed']);
    exit;
}

$raw  = isset($_GET['file']) ? (string)$_GET['file'] : '';
// 取 basename，防路径穿越；仅允许安全的单段 .apk 文件名
$name = basename($raw);
if (!preg_match('#^[A-Za-z0-9._-]+\.apk$#', $name)) {
    http_response_code(400);
    echo json_encode(['error' => 'invalid file']);
    exit;
}

$objKey = s3_object_key($name);

// 1) 对象须存在；metadata 带回上传时记录的校验值与大小
[$exists, $meta] = s3_head_object($objKey);
if (!$exists) {
    http_response_code(400);
    echo json_encode(['error' => 'not found']);
    exit;
}

$md5     = (string)($meta['md5'] ?? '');
$sha256  = (string)($meta['sha256'] ?? '');
$size    = (int)($meta['size'] ?? 0);

// 2) 读 CDN 签名主密钥（与 CDN 控制台主密钥一致）
$secret = @file_get_contents('/opt/aiverse-store/cdn_sign_key');
if ($secret === false || trim($secret) === '') {
    http_response_code(500);
    echo json_encode(['error' => 'server key missing']);
    exit;
}
$secret = trim($secret);

// 3) 阿里云 CDN 鉴权方式 A（Type A 标准）：
//    待哈希串 sstring = URI-timestamp-rand-uid-PrivateKey
//    md5hash = md5(sstring)；auth_key = timestamp-rand-uid-md5hash（uid 固定 0）
$uri     = '/' . $objKey;
// 阿里云 Type A：auth_key 里的 timestamp 是【过期时间】，必须 now + TTL
$t       = time() + $TTL;
$rand    = bin2hex(random_bytes(8));
$uid     = '0';
$sstring = $uri . '-' . $t . '-' . $rand . '-' . $uid . '-' . $secret;
$hash    = md5($sstring);
$authKey = $t . '-' . $rand . '-' . $uid . '-' . $hash;

// 4) 下载链接：dl 域名 + 对象路径 + 鉴权签名
$url = 'https://dl.aivapp.cn' . $uri . '?auth_key=' . urlencode($authKey);
// 链接只带 auth_key + 一个每签一次就变的 UUID（uuid，标准 v4 形态）：
// 固定值（ver/abi/src/exp）已按要求去掉，sha/内容指纹也从 URL 移除（改由响应头 ETag/Digest 提供）。
// r 不参与 CDN 校验，但会落进访问日志，用于把"同一条链接的多次请求"归到同一签次。
$ub = random_bytes(16);
$ub[6] = chr((ord($ub[6]) & 0x0f) | 0x40); // version 4
$ub[8] = chr((ord($ub[8]) & 0x3f) | 0x80); // variant RFC 4122
$uuid = vsprintf('%s%s-%s-%s-%s-%s%s%s', str_split(bin2hex($ub), 4));
$url .= '&uuid=' . $uuid;

// 5) 本站同源下载令牌（/dl/<名>?exp=..&k=..），用于签名链路兜底/自测，
//    避免 /dl/ 变成免鉴权直链（第 8 条修复）。
$tokenExp  = time() + 120;
$tokenKey  = trim((string)@file_get_contents('/opt/aiverse-store/dl_token_key'));
$token     = ($tokenKey === '') ? '' : hash_hmac('sha256', $name . '|' . $tokenExp, $tokenKey);
$proxyUrl  = ($token === '') ? '' : ('https://www.aivapp.cn/dl/' . rawurlencode($name) . '?exp=' . $tokenExp . '&k=' . $token);

echo json_encode([
    'url'         => $url,
    'proxy'       => $proxyUrl,
    'sign'        => $hash,
    't'           => $t,
    'expires_in'  => $TTL,
    'proxy_ttl'   => 120,
    'size'        => $size,
    'md5'         => $md5,
    'sha256'      => $sha256,
    'downloadId'  => $md5,
    'uid'         => 'aivapp-web',
]);
