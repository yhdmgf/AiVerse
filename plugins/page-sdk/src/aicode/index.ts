'use strict';

import { createAicodeBridge } from './bridge';
import type { AicodeBridge } from './types';

export * from './types';
export type { JsonObject, JsonPrimitive, JsonValue } from '@jieapi/plugin-sdk/types/common';
export type { PluginObservationPayloads } from '@jieapi/plugin-sdk/types/host';

window.aicode = createAicodeBridge();

declare global {
  const aicode: AicodeBridge;

  interface Window {
    aicode: AicodeBridge;
  }
}
