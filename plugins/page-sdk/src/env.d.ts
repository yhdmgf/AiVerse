/**
 * 页面 SDK 运行的宿主环境：WebView 注入的桥对象与宿主反向调用的全局钩子。
 * `window.aicode` 由页面桥入口声明。
 */

declare global {
  interface Window {
    /** 宿主注入的原生桥，见 PluginWebBridgeInstaller。 */
    __aicodeBridge?: { postMessage(message: string): void };
    /** 宿主回传调用结果：payload 为 `{ ok, data | error }` JSON。 */
    __aicodeResolve(id: string, payload: string): void;
    /** 宿主推送事件：payload 为 `{ name, payload }` JSON。 */
    __aicodeEvent(payload: string): void;
    /** 页面内返回键派发；处理器返回 true 表示已消费。 */
    __aicodeBack(): boolean;
    /** 宿主推送到浮层页面的消息。 */
    __aicodeOverlayMessage(payload: string): void;
  }
}

export {};
