import {NOT_RECEIVED_MESSAGE, TOO_SLOW_MESSAGE, getFileProblem} from '../shared/fileChecks';
import {UnreachableError, getCsrfHeader, getInstanceUrl, repeatWhileBusy} from './callSender';
import {FileError, isNotReceived, readFileError} from './fileErrors';
import {isRecord} from './frameCalls';

import type {UploadedFileI} from '../worker/protocol';

export interface UploadI {
    column: string;
    file: File;
    tableKey: string;
}

interface FileSendingI<AnswerType> {
    file: File;
    maxFileSizeBytes: number;
    readAnswer: (response: Response) => Promise<AnswerType | undefined>;
    url: string;
}

export type SendUploadType = (
    upload: UploadI,
    onProgress: (percent: number) => void,
    signal: AbortSignal
) => Promise<UploadedFileI>;

const CONTENT_TYPE = 'application/octet-stream';
const RECENT_PROGRESS_TIME = 30_000;
const SENDING_TIME = 130_000;
const SLOW_SENDING_TIME = 110_000;

export function createUploadSender(instanceId: string, maxFileSizeBytes: number): SendUploadType {
    const uploadsUrl = `${getInstanceUrl(instanceId)}/uploads`;

    return async ({column, file, tableKey}, onProgress, signal) => {
        const parameters = new URLSearchParams([
            ['key', tableKey],
            ['column', column],
        ]);

        return await sendFile(
            {file, maxFileSizeBytes, readAnswer: readUploadedFile, url: `${uploadsUrl}?${parameters}`},
            onProgress,
            signal
        );
    };
}

export async function sendFile<AnswerType>(
    {file, maxFileSizeBytes, readAnswer, url}: FileSendingI<AnswerType>,
    onProgress: (percent: number) => void,
    signal: AbortSignal
): Promise<AnswerType> {
    const problem = getFileProblem(file.size, maxFileSizeBytes);

    if (problem) {
        throw new FileError(problem, false);
    }

    let progressTime = 0;
    let startTime = 0;

    const send = () => {
        let sentPercent = 0;

        progressTime = 0;
        startTime = performance.now();

        onProgress(sentPercent);

        const receiveProgress = ({loaded, total}: ProgressEvent) => {
            const percent = total > 0 ? Math.floor((loaded / total) * 100) : 0;

            progressTime = performance.now();

            if (percent !== sentPercent) {
                sentPercent = percent;

                onProgress(percent);
            }
        };

        return postFile(url, file, receiveProgress, signal);
    };

    const createNotReceivedError = (code?: string) => {
        const now = performance.now();

        const isTooSlow = now - startTime >= SLOW_SENDING_TIME && now - progressTime <= RECENT_PROGRESS_TIME;

        return new FileError(isTooSlow ? TOO_SLOW_MESSAGE : NOT_RECEIVED_MESSAGE, true, code);
    };

    let response: Response;

    try {
        response = await repeatWhileBusy(send, {signal});
    } catch (error) {
        throw error instanceof UnreachableError ? createNotReceivedError() : error;
    }

    if (!response.ok) {
        const error = await readFileError(response);

        const code = error instanceof FileError ? error.code : undefined;

        throw isNotReceived(response.status, code) ? createNotReceivedError(code) : error;
    }

    const answer = await readAnswer(response);

    if (!answer) {
        throw createNotReceivedError();
    }

    return answer;
}

function encodeName(name: string) {
    return encodeURIComponent(name.replace(/\p{Cs}/gu, '\ufffd'));
}

function postFile(url: string, file: File, onProgress: (event: ProgressEvent) => void, signal: AbortSignal) {
    return new Promise<Response>((resolve, reject) => {
        const request = new XMLHttpRequest();

        const cancel = () => request.abort();

        const fail = () => {
            signal.removeEventListener('abort', cancel);

            reject(new UnreachableError('The server could not be reached.'));
        };

        request.addEventListener('abort', fail);
        request.addEventListener('error', fail);
        request.addEventListener('timeout', fail);

        request.addEventListener('load', () => {
            try {
                resolve(toResponse(request));

                signal.removeEventListener('abort', cancel);
            } catch {
                fail();
            }
        });

        request.upload.addEventListener('progress', onProgress);

        signal.addEventListener('abort', cancel, {once: true});

        request.open('POST', url);

        request.timeout = SENDING_TIME;

        const headers = {
            'Content-Type': CONTENT_TYPE,
            'X-ByteChef-File-Name': encodeName(file.name),
            ...getCsrfHeader(),
        };

        Object.entries(headers).forEach(([name, value]) => request.setRequestHeader(name, value));

        request.send(new Blob([file], {type: CONTENT_TYPE}));
    });
}

async function readUploadedFile(response: Response): Promise<UploadedFileI | undefined> {
    let value: unknown;

    try {
        value = await response.json();
    } catch {
        return undefined;
    }

    if (!isRecord(value)) {
        return undefined;
    }

    const {isPicture, name, size, type, uploadId} = value;

    return typeof isPicture === 'boolean' &&
        typeof name === 'string' &&
        typeof size === 'number' &&
        typeof type === 'string' &&
        typeof uploadId === 'string'
        ? {isPicture, name, size, type, uploadId}
        : undefined;
}

function toResponse(request: XMLHttpRequest) {
    const retryAfter = request.getResponseHeader('Retry-After');

    return new Response(request.responseText || null, {
        headers: retryAfter ? {'Retry-After': retryAfter} : {},
        status: request.status,
    });
}
