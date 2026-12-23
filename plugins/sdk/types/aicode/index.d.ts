import type { AicodeBridge } from './types';
export * from './types';
export type { JsonObject, JsonPrimitive, JsonValue } from '../common';
export type { PluginObservationPayloads } from '../host';
declare global {
    const aicode: AicodeBridge;
    interface Window {
        aicode: AicodeBridge;
    }
}
