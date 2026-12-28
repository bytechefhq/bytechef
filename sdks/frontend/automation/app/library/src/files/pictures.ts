import {isShownPicture, MAXIMUM_SHOWN_BYTES, readPictureHeader} from '../generated/pictures/pictureHeader';
import {FileError, readFileError, withFileErrors} from './fileErrors';
import {type FilePlaceI, type FileRequestI, getRetryTime, isTokenEnded, requestContent} from './requests';
import {createStartWindow} from './turns';

interface PictureRequestI {
    abortController: AbortController;
    failureCount: number;
    hasRepeatedForToken: boolean;
    pauseCount: number;
    pauseEndTime: number;
    place: FilePlaceI;
    reject: (error: unknown) => void;
    resolve: (picture: Blob) => void;
}

const FIRST_PAUSE_TIME = 2000;

const MAX_OPEN_PICTURES = 500;

const MAX_PAUSE_TIME = 60_000;

const MAX_PICTURE_TIME = 120_000;

const MAX_RUNNING_PICTURES = 3;

const NOT_LOADED_MESSAGE = 'The picture could not be loaded';

const PICTURES_PER_SECOND = 8;

const pictureRequests = new Set<PictureRequestI>();

const runningRequests = new Set<PictureRequestI>();

const startWindow = createStartWindow(PICTURES_PER_SECOND);

let failureCount = 0;
let isListening = false;
let pauseCount = 0;
let pauseEndTime = 0;
let timeoutId: ReturnType<typeof setTimeout> | undefined;

/**
 * Loads the picture of a row to show it with `<img>`. The type of the `Blob` comes from its bytes and is `image/jpeg`,
 * `image/png` or `image/webp`; everything else fails, whatever its name or type says. Use its address in `src` only, and
 * release it when the picture leaves. Fails with a `FileError`, or with the reason of the `signal`.
 */
export async function loadPicture(request: FileRequestI): Promise<Blob> {
    return await withFileErrors(() => requestPicture(request), request.signal);
}

function requestPicture({column, rowId, signal, tableKey}: FileRequestI): Promise<Blob> {
    return new Promise((resolve, reject) => {
        signal?.throwIfAborted();

        if (pictureRequests.size >= MAX_OPEN_PICTURES) {
            throw notLoadedError(true);
        }

        const end = () => {
            clearTimeout(endTimeoutId);

            signal?.removeEventListener('abort', cancel);

            pictureRequests.delete(request);
        };

        const request: PictureRequestI = {
            abortController: new AbortController(),
            failureCount: 0,
            hasRepeatedForToken: false,
            pauseCount: 0,
            pauseEndTime: 0,
            place: {column, rowId, tableKey},
            reject: (error) => {
                end();

                reject(error);
            },
            resolve: (picture) => {
                end();

                resolve(picture);
            },
        };

        const giveUp = (error: unknown) => {
            request.reject(error);

            request.abortController.abort();

            startNext();
        };

        const cancel = () => giveUp(signal?.reason);

        const endTimeoutId = setTimeout(() => giveUp(notLoadedError(true)), MAX_PICTURE_TIME);

        signal?.addEventListener('abort', cancel, {once: true});

        pictureRequests.add(request);

        if (!isListening) {
            isListening = true;

            window.addEventListener('online', resumeAll);
        }

        startNext();
    });
}

function findNextRequest(
    waitingRequests: PictureRequestI[],
    now: number
): {nextRequest?: PictureRequestI; waitTime: number} {
    let waitTime = MAX_PAUSE_TIME;

    for (const request of waitingRequests) {
        if (request.pauseEndTime <= now) {
            return {nextRequest: request, waitTime: 0};
        }

        waitTime = Math.min(waitTime, request.pauseEndTime - now);
    }

    return {waitTime};
}

function getPauseEndTime(count: number, retryTime: number): number {
    const pauseTime = Math.min(FIRST_PAUSE_TIME * 2 ** (count - 1), MAX_PAUSE_TIME);

    return performance.now() + Math.max(pauseTime, retryTime);
}

function notLoadedError(canRetry: boolean): FileError {
    return new FileError(NOT_LOADED_MESSAGE, {canRetry});
}

function pauseAll(request: PictureRequestI, retryTime = 0): void {
    if (request.pauseCount === pauseCount) {
        failureCount++;
        pauseCount++;
    }

    pauseEndTime = Math.max(pauseEndTime, getPauseEndTime(failureCount, retryTime));
}

function pauseOne(request: PictureRequestI, retryTime: number): void {
    request.failureCount++;

    request.pauseEndTime = getPauseEndTime(request.failureCount, retryTime);
}

async function readPicture(response: Response): Promise<Blob> {
    const reader = response.body?.getReader();

    const chunks: Uint8Array<ArrayBuffer>[] = [];

    let size = 0;

    while (reader) {
        const {done, value} = await reader.read();

        if (done) {
            break;
        }

        chunks.push(value);

        size += value.length;

        if (size > MAXIMUM_SHOWN_BYTES) {
            void reader.cancel().catch(() => undefined);

            throw notLoadedError(false);
        }
    }

    const bytes = new Uint8Array(await new Blob(chunks).arrayBuffer());

    const header = readPictureHeader(bytes);

    if (typeof header !== 'object' || !isShownPicture(header, bytes.length)) {
        throw notLoadedError(false);
    }

    return new Blob([bytes], {type: header.type});
}

async function receiveRefusal(request: PictureRequestI, response: Response): Promise<void> {
    const {status} = response;

    if (status === 408 || status === 429) {
        pauseAll(request, getRetryTime(response));
    } else if (status >= 500) {
        pauseOne(request, getRetryTime(response));
    } else if (!request.hasRepeatedForToken && (await isTokenEnded(response))) {
        request.hasRepeatedForToken = true;
    } else {
        failureCount = 0;

        request.reject(await readFileError(response));
    }
}

function resumeAll(): void {
    pauseEndTime = 0;

    pictureRequests.forEach((request) => {
        request.pauseEndTime = 0;
    });

    startNext();
}

async function run(request: PictureRequestI): Promise<void> {
    runningRequests.add(request);

    request.pauseCount = pauseCount;

    try {
        const response = await requestContent(request.place, 'SHOW', request.abortController.signal);

        if (response.ok) {
            const picture = await readPicture(response);

            failureCount = 0;

            request.resolve(picture);
        } else {
            await receiveRefusal(request, response);
        }
    } catch (error) {
        if (error instanceof FileError) {
            failureCount = 0;

            request.reject(error);
        } else if (pictureRequests.has(request)) {
            pauseAll(request);
        }
    } finally {
        runningRequests.delete(request);

        startNext();
    }
}

function startNext(): void {
    clearTimeout(timeoutId);

    while (runningRequests.size < MAX_RUNNING_PICTURES) {
        const waitingRequests = [...pictureRequests].filter((request) => !runningRequests.has(request));

        if (waitingRequests.length === 0) {
            return;
        }

        const now = performance.now();

        const sharedWaitTime = Math.max(startWindow.getWaitTime(), pauseEndTime - now);

        const {nextRequest, waitTime} =
            sharedWaitTime > 0
                ? {nextRequest: undefined, waitTime: sharedWaitTime}
                : findNextRequest(waitingRequests, now);

        if (!nextRequest) {
            timeoutId = setTimeout(startNext, Math.min(Math.ceil(waitTime), MAX_PAUSE_TIME));

            return;
        }

        startWindow.take();

        void run(nextRequest);
    }
}
