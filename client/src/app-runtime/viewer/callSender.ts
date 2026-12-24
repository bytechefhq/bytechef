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
    wait: (milliseconds: number, signal?: AbortSignal) => Promise<void> = waitUnlessStopped
): (call: CallRequestI, signal?: AbortSignal) => Promise<unknown> {
    if (!isInstanceId(instanceId)) {
        throw new Error('The address of the app is not valid.');
    }

    const url = `${INSTANCES_URL}/${instanceId}/calls`;

    return async (call, signal) => {
        const body = JSON.stringify(call);

        if (new TextEncoder().encode(body).length > MAXIMUM_BODY_BYTES) {
            throw new Error('A call can send at most 1 MB.');
        }

        const firstTryTime = performance.now();

        for (let retryCount = 0; ; retryCount++) {
            const response = await postCall(url, body);

            if (response.status !== 429) {
                return await readAnswer(response);
            }

            const retryTime = getRetrySeconds(response) * 1000;

            const isLastTry =
                call.method === 'summarize'
                    ? performance.now() - firstTryTime + retryTime > MAXIMUM_SUMMARY_WAIT_TIME
                    : retryCount === MAXIMUM_RETRIES;

            if (isLastTry) {
                return await readAnswer(response);
            }

            await wait(Math.min(retryTime, MAXIMUM_RETRY_TIME), signal);

            if (signal?.aborted) {
                throw new Error(STOPPED_MESSAGE);
            }
        }
    };
}

export function isInstanceId(instanceId: string) {
    return INSTANCE_ID_PATTERN.test(instanceId);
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

function getRetrySeconds(response: Response) {
    const seconds = Number(response.headers.get('Retry-After') ?? '');

    return Number.isSafeInteger(seconds) && seconds >= 1 ? seconds : 1;
}

async function postCall(url: string, body: string) {
    try {
        return await fetch(url, {
            body,
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
            method: 'POST',
        });
    } catch {
        throw new UnreachableError('The server could not be reached.');
    }
}

async function readAnswer(response: Response) {
    if (response.status === 401) {
        throw new SessionEndedError('Your session has ended. Sign in again.');
    }

    if (!response.ok) {
        const {detail, errorCode} = await readProblem(response);

        throw new CallError(detail || (response.status === 403 ? FORBIDDEN_MESSAGE : UNANSWERED_MESSAGE), errorCode);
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
