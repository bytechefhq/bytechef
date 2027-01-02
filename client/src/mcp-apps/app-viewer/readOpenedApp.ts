import {toRecord} from '@/mcp-apps/shared/toRecord';

import {parseRecord, readText} from './appTools';
import {toWebAddress} from './viewApp';

export interface OpenedAppI {
    appId: number;
    name: string;
    previewAddress?: string;
}

interface OpenResultI {
    content?: {text?: unknown; type: string}[];
    structuredContent?: unknown;
}

export function readOpenedApp(result: OpenResultI): OpenedAppI | undefined {
    const {appId, name, previewAddress} = toRecord(result.structuredContent) ?? readRecord(result);

    if (!Number.isSafeInteger(appId) || typeof name !== 'string') {
        return undefined;
    }

    const address = toWebAddress(previewAddress);

    return {appId: appId as number, name, ...(address && {previewAddress: address})};
}

function readRecord(result: OpenResultI): Record<string, unknown> {
    try {
        return parseRecord(readText(result));
    } catch {
        return {};
    }
}
