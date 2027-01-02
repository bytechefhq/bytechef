import {createSha256, toHex} from '@/app-runtime/viewer/sha256';
import {toRecord} from '@/mcp-apps/shared/toRecord';

import type {LoadedAppI} from '@/app-runtime/viewer/loadApp';
import type {AppUserI} from '@/app-runtime/worker/workerSource';

export interface ViewAppI extends LoadedAppI {
    columnNames: Set<string>;
    isAskedBefore: boolean;
    tables: unknown[];
    workflows: unknown[];
}

const NO_SOURCE_MESSAGE = 'Nothing was saved yet. The app appears here after the first save.';
const TOO_LARGE_MESSAGE = 'The source of this app is too large for this view. Open the preview in ByteChef instead.';
const UNLOADED_MESSAGE = 'The app could not be loaded.';

export function toViewApp({
    lastReportState,
    name,
    previewAddress,
    source,
    sourceSha256,
    status,
    tables,
    user,
    workflows,
}: Record<string, unknown>): ViewAppI {
    if (status === 'NO_SOURCE') {
        throw new Error(NO_SOURCE_MESSAGE);
    }

    if (status === 'SOURCE_TOO_LARGE') {
        throw new Error(TOO_LARGE_MESSAGE);
    }

    if (typeof name !== 'string' || typeof source !== 'string' || typeof sourceSha256 !== 'string') {
        throw new Error(UNLOADED_MESSAGE);
    }

    if (toHex(createSha256(source)) !== sourceSha256) {
        throw new Error('The source of the app does not match its checksum, so it was not started.');
    }

    const tableList = Array.isArray(tables) ? tables : [];
    const publicUrl = toWebAddress(previewAddress);

    return {
        appName: name,
        columnNames: new Set(tableList.flatMap((table) => Object.keys(toRecord(toRecord(table)?.columns) ?? {}))),
        environment: 'DEVELOPMENT',
        hasIcon: false,
        isAskedBefore: typeof lastReportState === 'string',
        maxFileSizeBytes: 0,
        ...(publicUrl && {publicUrl}),
        sha256: sourceSha256,
        source,
        tables: tableList,
        user: toUser(toRecord(user) ?? {}),
        workflows: Array.isArray(workflows) ? workflows : [],
    };
}

export function toWebAddress(address: unknown): string | undefined {
    if (typeof address !== 'string') {
        return undefined;
    }

    try {
        const {href, protocol} = new URL(address);

        return protocol === 'https:' || protocol === 'http:' ? href : undefined;
    } catch {
        return undefined;
    }
}

function toUser({id, login, name}: Record<string, unknown>): AppUserI {
    if ((typeof id !== 'number' && typeof id !== 'string') || typeof login !== 'string') {
        throw new Error(UNLOADED_MESSAGE);
    }

    return {id, login, name: typeof name === 'string' && name ? name : login};
}
