---
description: "Binary IPC and streaming: IPC socket handshake, 16-byte frames, flow-control limits, binaryResult / AsyncIterable, NDJSON fallback and workflow streaming limits."
---

# Binary IPC and Streaming

The SDK package version is `0.3.0`, which already contains this implementation.

## Startup and handshake

- The host creates a local socket at `<aiverseDir>/ipc/<8-hex>.sock`. If the path inside the container exceeds 100 UTF-8 bytes, the whole process falls back to NDJSON and no IPC environment variables are injected.
- Process environment adds `AICODE_IPC_SOCKET` (container-side socket path) and `AICODE_IPC_TOKEN` (hex of 16 random bytes); without them the SDK uses NDJSON only. Other plugin environment variables are listed in [Runtime Protocol](/en/advanced/plugin/runtime).
- SDK `definePlugin()` attempts to connect a `PluginIpcServer` first. Once listening, it writes the JSON-RPC notification `{"jsonrpc":"2.0","method":"ipc.ready","params":{"socket":"..."}}` to stdout.
- After connecting, the host sends a `PING` frame (streamId 0, meta `{token, window: 262144}`). The SDK verifies `token` and replies `PONG` (`{ok:true, window?}`); failure or timeout disconnects and marks IPC unavailable.
- Before the handshake completes, SDK `hostCall` / `emit` still use NDJSON; after it they switch to IPC. Host requests (`tool.invoke`, etc.) may arrive on either stdin or IPC, so the SDK listens to both. The host handshake timeout and write timeout are 10 seconds each.
- NDJSON remains the fallback channel: if a host call fails with `PLUGIN_IPC_UNAVAILABLE` / `PLUGIN_IPC_NOT_CONNECTED` / `PLUGIN_IPC_CLOSED`, it falls back to stdin/stdout. Binary payloads fall back as `args.payloadBase64`, and results are read from `base64` or `payloadBase64`.

## Frame format

- 16-byte header, network byte order: magic `0x4143` ("AC"), version `1`, type (1 byte), streamId (uint32), metaLen (uint32), payloadLen (uint32).
- Frame types: `REQ(1)`, `RESP(2)`, `ERR(3)`, `STREAM_DATA(4)`, `STREAM_END(5)`, `EVENT(6)`, `PING(7)`, `PONG(8)`, `WINDOW_UPDATE(9)`.
- `meta` is UTF-8 JSON ≤ 1 MiB; one frame payload ≤ 16 MiB; one stream is capped at 64 MiB cumulative; default chunk 64 KiB. Host side allows at most 8 concurrent calls, a 48 MiB buffer budget and a 256 KiB stream window, replenished by `WINDOW_UPDATE`.
- Request meta: `{method, params?: {handler, args}, streamed?, timeoutMs?}`. Event frame meta: `{name, payload}`.
- Error frame meta is `{code, message}`; call timeout throws `PLUGIN_TIMEOUT`, concurrency or buffer budget overflow throws `IPC_LIMIT`, and exceeding a payload or cumulative stream limit throws `PAYLOAD_TOO_LARGE`.

## SDK handler contract

`PluginHandler = (args, context?: PluginRequestContext) => ...`. `PluginRequestContext` fields:

| Field | Meaning |
|---|---|
| `method` | Current JSON-RPC method (for example `backend.invoke`, `workflow.invoke`) |
| `streamId` | IPC stream ID (0 or absent on NDJSON) |
| `signal` | Cancellation signal aborted by host cancel/timeout |
| `payload` | Complete binary payload sent with the request (`Buffer` / `Uint8Array`; empty if none) |
| `payloadStream` | Async iterable for upload-style calls (`uploadBinary`); the handler must consume it before returning or gets `UPLOAD_INCOMPLETE` |

Return value determines transport:

- Plain object / array / string: `RESP` with meta `{result}`; values larger than one chunk (about 64 KiB) are split into `RESP` + `STREAM_DATA` + `STREAM_END`.
- `Uint8Array`: binary `RESP` whose payload is the bytes; values over 16 MiB must become an `AsyncIterable`.
- `binaryResult(payload, meta?)`: binary payload plus custom meta (for example backend `readFile` returning `{payload, meta:{...}}`).
- `AsyncIterable`: each item is sent as `STREAM_DATA`; an item can be `Uint8Array`, `{meta?, payload?}`, or an object used directly as meta; the iterator return value goes into `STREAM_END.meta.result`.
- Throw: `ERR` frame, `code = error.code || "PLUGIN_ERROR"`.

`PluginIpcServer` is exported by the SDK for standalone use; `isBinaryResult`, `binaryResult`, `encodeFrame`, `FrameDecoder` and other frame helpers are also exported from `@jieapi/plugin-sdk`.

## Workflow streaming

- The host first calls `handlers.startTurn` through binary IPC with `workflow.invoke` (30-minute timeout), treating each `STREAM_DATA` meta as a workflow event (if `meta.type` exists it is the event; otherwise `meta.event`, or parse a UTF-8 JSON payload object).
- Under NDJSON fallback, the SDK supports a `workflow.invoke` handler returning `AsyncIterable`: instead of returning each yielded item as the result, it calls `emitWorkflowEvent(turnId, item)` for each item to send `workflow.event` notifications (`turnId` comes from `args.turnId`), and the iterator return value becomes the final JSON-RPC `result`.
- Important: on the binary path the host consumes only stream event chunks and ignores `STREAM_END.meta.result`. Async generators must therefore explicitly `yield { type: "turn.completed", workflowState: ... }` or another terminal event instead of relying on `return`.
- If a stream breaks or times out with `PLUGIN_IPC_UNAVAILABLE`, `PLUGIN_IPC_NOT_CONNECTED`, or `PLUGIN_IPC_CLOSED`, the host automatically falls back to the event-bus path. See [Workflows](/en/advanced/plugin/workflows).

## Host-side new invocation methods (source-internal)

`PluginRuntimeManager` adds: `invokeBinary(pluginId, version, runtime, handler, args, payload, method="backend.invoke", timeoutMs=120_000)`, `uploadBinary(...)` (default 120 seconds), `openBinaryStream(...)` (default 120 seconds), and `invokeWorkflow(...)` / `openWorkflowStream(...)` (30 minutes). These call plugin handlers by `method` + `params.handler`; the SDK allows seven methods: `tool.invoke`, `hook.invoke`, `ui.invoke`, `dashboard.invoke`, `backend.invoke`, `workflow.invoke`, and `sessions.invoke`.

## SDK helpers and environment

- `createEventCoalescer({windowMs?, send, merge?})` returns a `CoalescedEventSender` with a default 16 ms window, merging consecutive events with the same key (`push(name, payload, keyOrOptions?)`, `flush(key?)`, `dispose()`); events carrying `rawPayload` are not merged.
- `emit(name, payload, rawPayload?)`: the optional third `Uint8Array` travels as an IPC `EVENT` frame (NDJSON still uses a `plugin.event` notification). The host mainly forwards `plugin.event` to plugin pages; `workflow.event` goes to the workflow bus.
- `githubMirror()` reads `AICODE_GITHUB_MIRROR` and returns an empty string when unset; the host injects the mirror prefix only when the plugin store's download mirror (`downloadMirror`) is non-empty.
- `githubUrl(url, mirror?)` mirrors only `github.com`, `raw.githubusercontent.com`, `objects.githubusercontent.com`, and `codeload.github.com`; it supports a `{url}` placeholder in the mirror string, otherwise prefixes the URL. `api.github.com` and login pages are not rewritten.
- `AICODE_PLUGIN_VERSION` is also injected. Mirror changes take effect after the plugin process restarts.
