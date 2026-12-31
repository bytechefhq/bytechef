import type {RowId} from '../core/types';
import {readRefusal} from './fileErrors';
import {wait} from './turns';

export interface FilePlaceI {
    /** The File column. */
    column: string;
    rowId: RowId;
    tableKey: string;
}

export interface FileRequestI extends FilePlaceI {
    signal?: AbortSignal;
}

export const UPLOADS_ADDRESS = '/api/files/uploads';

const CONTENT_ADDRESS = '/api/files/content';

const DEFAULT_RETRY_TIME = 1000;

const HEADERS_TIME = 30_000;

const MAX_BUSY_REPEATS = 3;

const MAX_RETRY_TIME = 60_000;

export function getRetryTime(response: Response): number {
    const seconds = Number(response.headers.get('Retry-After') ?? '');

    return Number.isSafeInteger(seconds) && seconds >= 1
        ? Math.min(seconds * 1000, MAX_RETRY_TIME)
        : DEFAULT_RETRY_TIME;
}

export async function isTokenEnded(response: Response): Promise<boolean> {
    if (response.status !== 401) {
        return false;
    }

    const {code} = await readRefusal(response);

    return code === 'APP_USER_TOKEN_INVALID';
}

export async function repeatRequest(send: () => Promise<Response>, signal: AbortSignal): Promise<Response> {
    let busyCount = 0;
    let hasRepeatedForToken = false;

    for (;;) {
        const response = await send();

        if (response.status === 429 && busyCount < MAX_BUSY_REPEATS) {
            busyCount++;

            await wait(getRetryTime(response), signal);
        } else if (!hasRepeatedForToken && (await isTokenEnded(response))) {
            hasRepeatedForToken = true;
        } else {
            return response;
        }

        signal.throwIfAborted();
    }
}

export async function requestContent(
    {column, rowId, tableKey}: FilePlaceI,
    purpose: 'SAVE' | 'SHOW',
    signal: AbortSignal
): Promise<Response> {
    return await fetchFile(
        CONTENT_ADDRESS,
        {
            body: JSON.stringify({column, key: tableKey, purpose, rowId}),
            headers: {'Content-Type': 'application/json'},
            method: 'POST',
        },
        signal
    );
}

export async function fetchFile(address: string, init: RequestInit, signal: AbortSignal): Promise<Response> {
    signal.throwIfAborted();

    const abortController = new AbortController();

    let isWaitingForHeaders = true;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const end = () => abortController.abort(signal.reason);

    const cancel = () => {
        if (isWaitingForHeaders) {
            timeoutId = setTimeout(end, HEADERS_TIME);
        } else {
            end();
        }
    };

    signal.addEventListener('abort', cancel, {once: true});

    try {
        const response = await fetch(address, {
            ...init,
            credentials: 'same-origin',
            redirect: 'manual',
            signal: abortController.signal,
        });

        if (signal.aborted) {
            end();
        }

        signal.throwIfAborted();

        return response;
    } finally {
        isWaitingForHeaders = false;

        clearTimeout(timeoutId);
    }
}
