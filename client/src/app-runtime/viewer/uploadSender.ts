import {UnreachableError, getCsrfHeader, getInstanceUrl, repeatWhileBusy} from './callSender';
import {FileError, NOT_RECEIVED_MESSAGE, isNotReceived, readFileError} from './fileErrors';
import {isRecord} from './frameCalls';

import type {UploadedFileI} from '../worker/protocol';

export interface UploadI {
    column: string;
    file: File;
    tableKey: string;
}

export type SendUploadType = (
    upload: UploadI,
    onProgress: (percent: number) => void,
    signal: AbortSignal
) => Promise<UploadedFileI>;

const BYTES_PER_MEGABYTE = 1024 * 1024;
const CONTENT_TYPE = 'application/octet-stream';
const RECENT_PROGRESS_TIME = 30_000;
const SENDING_TIME = 130_000;
const SLOW_SENDING_TIME = 110_000;

const TOO_SLOW_MESSAGE =
    'The connection is too slow to send this file in two minutes. Try again on a faster connection.';

export function checkFile({size}: File, maxFileSizeBytes: number): void {
    if (maxFileSizeBytes === 0) {
        throw new FileError('Files cannot be uploaded on this server', false);
    }

    if (size === 0) {
        throw new FileError('The file is empty', false);
    }
}

export function createUploadSender(instanceId: string, maxFileSizeBytes: number): SendUploadType {
    const uploadsUrl = `${getInstanceUrl(instanceId)}/uploads`;

    return async ({column, file, tableKey}, onProgress, signal) => {
        checkFile(file, maxFileSizeBytes);

        if (file.size > maxFileSizeBytes) {
            throw new FileError(`The file is larger than ${formatSize(maxFileSizeBytes)}`, false);
        }

        const parameters = new URLSearchParams([
            ['key', tableKey],
            ['column', column],
        ]);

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

            return postFile(`${uploadsUrl}?${parameters}`, file, receiveProgress, signal);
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

        const uploadedFile = await readUploadedFile(response);

        if (!uploadedFile) {
            throw createNotReceivedError();
        }

        return uploadedFile;
    };
}

function encodeName(name: string) {
    return encodeURIComponent(name.replace(/\p{Cs}/gu, '\ufffd'));
}

function formatSize(sizeBytes: number) {
    return sizeBytes % BYTES_PER_MEGABYTE === 0 ? `${sizeBytes / BYTES_PER_MEGABYTE} MB` : `${sizeBytes} bytes`;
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
