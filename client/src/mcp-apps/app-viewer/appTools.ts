import {CallError} from '@/app-runtime/shared/chat/callErrors';
import {toRecord} from '@/mcp-apps/shared/toRecord';

import type {PreviewReportI} from '@/app-runtime/viewer/previewReports';
import type {SelectedPartI} from '@/app-runtime/viewer/selection';
import type {App} from '@modelcontextprotocol/ext-apps';

export type HostType = Pick<App, 'callServerTool' | 'openLink' | 'sendMessage' | 'updateModelContext'>;

export interface AppToolsI {
    getSourceSha256: () => Promise<string | null>;
    readApp: () => Promise<Record<string, unknown>>;
    report: (report: PreviewReportI) => Promise<void>;
    select: (sha256: string, part: SelectedPartI) => Promise<Record<string, unknown>>;
}

interface ToolResultI {
    content?: {text?: unknown; type: string}[];
    isError?: boolean;
}

const UNREADABLE_MESSAGE = 'ByteChef sent an answer that cannot be read.';

export function createAppTools(host: Pick<HostType, 'callServerTool'>, appId: number): AppToolsI {
    const call = async (name: string, toolArguments: Record<string, unknown> = {}) => {
        const result = (await host.callServerTool({arguments: {appId, ...toolArguments}, name})) as ToolResultI;

        const text = readText(result);

        if (result.isError) {
            throw new CallError(text || 'ByteChef refused the call.');
        }

        return parseRecord(text);
    };

    return {
        getSourceSha256: async () => {
            const {sourceSha256} = await call('getAppViewState');

            return typeof sourceSha256 === 'string' ? sourceSha256 : null;
        },
        readApp: () => call('readAppView'),
        report: async ({errors, sha256, state}) => {
            await call('reportAppView', {report: {errors, sourceSha256: sha256, state}});
        },
        select: (sha256, part) => call('selectInAppView', {selection: {...part, sourceSha256: sha256}}),
    };
}

export function parseRecord(text: string): Record<string, unknown> {
    try {
        const value = toRecord(JSON.parse(text));

        if (value) {
            return value;
        }
    } catch {
        throw new Error(UNREADABLE_MESSAGE);
    }

    throw new Error(UNREADABLE_MESSAGE);
}

export function readText({content}: ToolResultI) {
    const textContent = content?.find(({type}) => type === 'text');

    return typeof textContent?.text === 'string' ? textContent.text : '';
}
