import type {TableFileUpload} from '../core/types';
import {
    EMPTY_MESSAGE,
    NOT_RECEIVED_MESSAGE,
    TOO_SLOW_MESSAGE,
    UPLOADS_OFF_MESSAGE,
    getFileProblem,
} from '../generated/pictures/fileChecks';
import {prepareFile} from '../generated/pictures/prepareFile';
import {PictureError} from '../generated/pictures/preparePicture';
import {runWithTimeLimit} from '../generated/pictures/timeLimit';
import {
    FileError,
    noSignInError,
    notReceivedError,
    readFileError,
    readRefusal,
    serviceFailedError,
    signInError,
    withFileErrors,
} from './fileErrors';
import {repeatRequest, UPLOADS_ADDRESS} from './requests';
import {createTurns, untilAborted} from './turns';

export type UploadState = 'preparing' | 'sending';

export interface UploadFileOptionsI {
    /** The File column. */
    column: string;
    file: File;
    /** `percent` is that of the sending; it starts again at 0 when the file is sent again. */
    onProgress?: (state: UploadState, percent: number) => void;
    /** Whether only pictures are accepted. */
    pictures?: boolean;
    signal?: AbortSignal;
    tableKey: string;
}

interface LimitAnswerI {
    maxFileSizeBytes: number;
    response: Response;
}

const CONTENT_TYPE = 'application/octet-stream';

const LIMIT_TIME = 30_000;

const MAX_WAITING_UPLOADS = 10;

const RECENT_PROGRESS_TIME = 30_000;

const SENDING_TIME = 130_000;

const SLOW_SENDING_TIME = 110_000;

const SMALL_HOST_MAX_FILE_SIZE_BYTES = 4 * 1024 * 1024;

const TOO_MANY_UPLOADS_MESSAGE = 'Too many files are waiting to be uploaded. Try again in a moment.';

const uploadTurns = createTurns();

let hostMaxFileSizeBytes = Infinity;
let knownMaxFileSizeBytes: number | undefined;

/**
 * Sends a file and gives back the upload, which an insert or an update takes as the value of the column. A JPEG, PNG or
 * WebP picture is redrawn before, so that it loses the place where it was taken and fits the limit. Fails with a
 * `FileError`, or with the reason of the `signal`.
 */
export async function uploadFile({
    column,
    file,
    onProgress,
    pictures = false,
    signal = new AbortController().signal,
    tableKey,
}: UploadFileOptionsI): Promise<TableFileUpload> {
    signal.throwIfAborted();

    if (file.size === 0) {
        throw new FileError(EMPTY_MESSAGE);
    }

    if (uploadTurns.getWaitingCount() >= MAX_WAITING_UPLOADS) {
        throw new FileError(TOO_MANY_UPLOADS_MESSAGE, {canRetry: true});
    }

    const parameters = new URLSearchParams([
        ['key', tableKey],
        ['column', column],
    ]);

    const report = (state: UploadState, percent: number) => {
        if (!signal.aborted) {
            onProgress?.(state, percent);
        }
    };

    const upload = () => prepareAndSend(file, pictures, `${UPLOADS_ADDRESS}?${parameters}`, report, signal);

    return await withFileErrors(() => untilAborted(uploadTurns.run(upload, signal), signal), signal);
}

async function prepareAndSend(
    file: File,
    isPictures: boolean,
    url: string,
    report: (state: UploadState, percent: number) => void,
    signal: AbortSignal
): Promise<TableFileUpload> {
    const prepare = async (maxFileSizeBytes: number) => {
        try {
            const preparedFile = await prepareFile(file, isPictures, maxFileSizeBytes, signal);

            signal.throwIfAborted();

            return preparedFile;
        } catch (error) {
            signal.throwIfAborted();

            throw error instanceof PictureError ? new FileError(error.message, {canRetry: error.canRetry}) : error;
        }
    };

    const send = (preparedFile: File) =>
        repeatRequest(async () => {
            const {maxFileSizeBytes, response} = await requestLimit(true);

            signal.throwIfAborted();

            if (!response.ok) {
                return response;
            }

            const problem = getFileProblem(preparedFile.size, maxFileSizeBytes);

            if (problem) {
                throw new FileError(problem);
            }

            return await postFile(url, preparedFile, (percent) => report('sending', percent), signal);
        }, signal);

    report('preparing', 0);

    const preparationLimit = await getPreparationLimit(signal);

    const preparedFile = await prepare(preparationLimit);

    let response = await send(preparedFile);

    if (await isRefusedByHost(response)) {
        hostMaxFileSizeBytes = SMALL_HOST_MAX_FILE_SIZE_BYTES;

        if (preparedFile !== file && Math.min(preparedFile.size, preparationLimit) > hostMaxFileSizeBytes) {
            report('preparing', 0);

            response = await send(await prepare(hostMaxFileSizeBytes));
        }
    }

    if (!response.ok) {
        throw await readFileError(response);
    }

    return await readUpload(response);
}

async function getPreparationLimit(signal: AbortSignal): Promise<number> {
    if (knownMaxFileSizeBytes !== undefined) {
        return Math.min(knownMaxFileSizeBytes, hostMaxFileSizeBytes);
    }

    let preparationLimit = 0;

    const response = await repeatRequest(async () => {
        const limitAnswer = await requestLimit(false);

        preparationLimit = limitAnswer.maxFileSizeBytes;

        return limitAnswer.response;
    }, signal);

    signal.throwIfAborted();

    if (!response.ok) {
        throw await readFileError(response);
    }

    return Math.min(preparationLimit, hostMaxFileSizeBytes);
}

async function requestLimit(isBeforeUpload: boolean): Promise<LimitAnswerI> {
    const headers: Record<string, string> = isBeforeUpload ? {'X-ByteChef-File-Upload': '1'} : {};

    const request = async (): Promise<LimitAnswerI> => {
        let response: Response;

        try {
            response = await fetch(UPLOADS_ADDRESS, {credentials: 'same-origin', headers, redirect: 'manual'});
        } catch {
            throw notReceivedError();
        }

        return {maxFileSizeBytes: response.ok ? await readLimit(response) : 0, response};
    };

    return await runWithTimeLimit(request, {
        createError: () => notReceivedError(),
        signal: new AbortController().signal,
        time: LIMIT_TIME,
    });
}

async function readLimit(response: Response): Promise<number> {
    const {maxFileSizeBytes, uploadStatus} = await readJson(response);

    if (typeof maxFileSizeBytes !== 'number' || !(maxFileSizeBytes >= 0)) {
        throw serviceFailedError();
    }

    knownMaxFileSizeBytes = maxFileSizeBytes || undefined;

    if (maxFileSizeBytes === 0) {
        throw new FileError(UPLOADS_OFF_MESSAGE);
    }

    if (uploadStatus === 'NO_SIGN_IN') {
        throw noSignInError();
    }

    if (uploadStatus === 'SIGN_IN_NEEDED') {
        throw signInError();
    }

    return maxFileSizeBytes;
}

async function readUpload(response: Response): Promise<TableFileUpload> {
    const {isPicture, name, size, type, uploadId} = await readJson(response);

    if (
        typeof isPicture !== 'boolean' ||
        typeof name !== 'string' ||
        typeof size !== 'number' ||
        typeof type !== 'string' ||
        typeof uploadId !== 'string'
    ) {
        throw serviceFailedError();
    }

    return {isPicture, name, size, type, uploadId};
}

async function readJson(response: Response): Promise<Record<string, unknown>> {
    try {
        const value = (await response.json()) as Record<string, unknown> | null;

        return value ?? {};
    } catch {
        return {};
    }
}

async function isRefusedByHost(response: Response): Promise<boolean> {
    if (response.status !== 413) {
        return false;
    }

    const {code} = await readRefusal(response);

    return code === undefined;
}

function encodeName(name: string): string {
    return encodeURIComponent(name.replace(/\p{Cs}/gu, '\ufffd'));
}

function postFile(
    url: string,
    file: File,
    onProgress: (percent: number) => void,
    signal: AbortSignal
): Promise<Response> {
    return new Promise((resolve, reject) => {
        const request = new XMLHttpRequest();
        const startTime = performance.now();

        let progressTime = startTime;
        let sentPercent = 0;

        const cancel = () => request.abort();

        const end = () => signal.removeEventListener('abort', cancel);

        const createNotReceivedError = () => {
            const now = performance.now();

            const isTooSlow = now - startTime >= SLOW_SENDING_TIME && now - progressTime <= RECENT_PROGRESS_TIME;

            return notReceivedError(isTooSlow ? TOO_SLOW_MESSAGE : NOT_RECEIVED_MESSAGE);
        };

        const fail = () => {
            end();

            reject(signal.aborted ? signal.reason : createNotReceivedError());
        };

        const receiveAnswer = async () => {
            end();

            const response = toResponse(request);
            const {code} = await readRefusal(response);

            if (response.status === 408 || code === 'APP_FILE_NOT_RECEIVED') {
                throw createNotReceivedError();
            }

            return response;
        };

        request.addEventListener('abort', fail);
        request.addEventListener('error', fail);
        request.addEventListener('timeout', fail);
        request.addEventListener('load', () => {
            receiveAnswer().then(resolve, reject);
        });

        request.upload.addEventListener('progress', ({loaded, total}) => {
            const percent = total > 0 ? Math.floor((loaded / total) * 100) : 0;

            progressTime = performance.now();

            if (percent !== sentPercent) {
                sentPercent = percent;

                onProgress(percent);
            }
        });

        signal.addEventListener('abort', cancel, {once: true});

        request.open('POST', url);

        request.timeout = SENDING_TIME;

        request.setRequestHeader('Content-Type', CONTENT_TYPE);
        request.setRequestHeader('X-ByteChef-File-Name', encodeName(file.name));

        onProgress(sentPercent);

        request.send(new Blob([file], {type: CONTENT_TYPE}));
    });
}

function toResponse(request: XMLHttpRequest): Response {
    const retryAfter = request.getResponseHeader('Retry-After');

    return new Response(request.responseText || null, {
        headers: retryAfter === null ? {} : {'Retry-After': retryAfter},
        status: request.status,
    });
}
