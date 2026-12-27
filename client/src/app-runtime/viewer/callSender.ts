import {getCookie} from '@/shared/util/cookie-utils';

import {STOPPED_MESSAGE} from './callQueue';

import type {CallRequestI} from '../worker/protocol';

export const INSTANCES_URL = '/api/automation/internal/bytechef-app-instances';

const FORBIDDEN_MESSAGE = 'You are not allowed to use this app or this function.';

const INSTANCE_ID_PATTERN = /^\d{1,19}$/;

const MAXIMUM_BODY_BYTES = 1_048_576;
const MAXIMUM_RETRIES = 3;
const MAXIMUM_RETRY_TIME = 60_000;
const MAXIMUM_SUMMARY_WAIT_TIME = 60_000;

const UNANSWERED_MESSAGE = 'The server could not answer the call.';

type WaitType = (milliseconds: number, signal?: AbortSignal) => Promise<void>;

interface RepeatOptionsI {
    isLastTry?: (retryCount: number, retryTime: number) => boolean;
    signal?: AbortSignal;
    wait?: WaitType;
}

export class CallError extends Error {
    constructor(
        message: string,
        readonly code?: string
    ) {
        super(message);
    }
}

export class SessionEndedError extends Error {}

export class UnreachableError extends Error {}

export function createCallSender(
    instanceId: string,
    wait: WaitType = waitUnlessStopped
): (call: CallRequestI, signal?: AbortSignal) => Promise<unknown> {
    const url = `${getInstanceUrl(instanceId)}/calls`;

    return async (call, signal) => {
        const body = JSON.stringify(call);

        if (new TextEncoder().encode(body).length > MAXIMUM_BODY_BYTES) {
            throw new Error('A call can send at most 1 MB.');
        }

        const firstTryTime = performance.now();

        const isSummaryOver = (_: number, retryTime: number) =>
            performance.now() - firstTryTime + retryTime > MAXIMUM_SUMMARY_WAIT_TIME;

        const response = await repeatWhileBusy(() => postJson(url, body), {
            ...(call.method === 'summarize' && {isLastTry: isSummaryOver}),
            signal,
            wait,
        });

        return await readAnswer(response);
    };
}

export function getCsrfHeader() {
    return {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''};
}

export function getInstanceUrl(instanceId: string) {
    if (!isInstanceId(instanceId)) {
        throw new Error('The address of the app is not valid.');
    }

    return `${INSTANCES_URL}/${instanceId}`;
}

export function getRetryTime(response: Response) {
    const seconds = Number(response.headers.get('Retry-After') ?? '');

    return Number.isSafeInteger(seconds) && seconds >= 1 ? seconds * 1000 : 1000;
}

export function isInstanceId(instanceId: string) {
    return INSTANCE_ID_PATTERN.test(instanceId);
}

export async function postJson(url: string, body: string, signal?: AbortSignal) {
    try {
        return await fetch(url, {
            body,
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', ...getCsrfHeader()},
            method: 'POST',
            signal,
        });
    } catch {
        throw new UnreachableError('The server could not be reached.');
    }
}

export async function readError(response: Response): Promise<CallError | SessionEndedError> {
    if (response.status === 401) {
        return new SessionEndedError('Your session has ended. Sign in again.');
    }

    const {detail, errorCode} = await readProblem(response);

    return new CallError(detail || (response.status === 403 ? FORBIDDEN_MESSAGE : UNANSWERED_MESSAGE), errorCode);
}

export async function readProblem(response: Response): Promise<{detail?: string; errorCode?: string}> {
    try {
        const {detail, errorCode} = (await response.json()) as {detail?: unknown; errorCode?: unknown};

        return {
            ...(typeof detail === 'string' && detail && {detail}),
            ...(typeof errorCode === 'string' && errorCode && {errorCode}),
        };
    } catch {
        return {};
    }
}

export async function repeatWhileBusy(
    send: () => Promise<Response>,
    {isLastTry = (retryCount) => retryCount === MAXIMUM_RETRIES, signal, wait = waitUnlessStopped}: RepeatOptionsI = {}
): Promise<Response> {
    for (let retryCount = 0; ; retryCount++) {
        const response = await send();

        if (response.status !== 429) {
            return response;
        }

        const retryTime = getRetryTime(response);

        if (isLastTry(retryCount, retryTime)) {
            return response;
        }

        await wait(Math.min(retryTime, MAXIMUM_RETRY_TIME), signal);

        if (signal?.aborted) {
            throw new Error(STOPPED_MESSAGE);
        }
    }
}

async function readAnswer(response: Response) {
    if (!response.ok) {
        throw await readError(response);
    }

    try {
        return (await response.json()) as unknown;
    } catch {
        throw new Error(UNANSWERED_MESSAGE);
    }
}

function waitUnlessStopped(milliseconds: number, signal?: AbortSignal) {
    return new Promise<void>((resolve) => {
        if (signal?.aborted) {
            resolve();

            return;
        }

        const resume = () => {
            clearTimeout(timeoutId);

            signal?.removeEventListener('abort', resume);

            resolve();
        };

        const timeoutId = setTimeout(resume, milliseconds);

        signal?.addEventListener('abort', resume);
    });
}
