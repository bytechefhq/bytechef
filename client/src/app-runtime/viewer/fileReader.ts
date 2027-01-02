import {NOT_RECEIVED_MESSAGE} from '../shared/fileChecks';
import {DEFAULT_NAME} from '../shared/fileNames';
import {MAXIMUM_SHOWN_BYTES, type PictureHeaderI, isShownPicture, readPictureHeader} from '../shared/pictureHeader';
import {runWithTimeLimit} from '../shared/timeLimit';
import {getInstanceUrl, getRetryTime, postJson, repeatWhileBusy} from './callSender';
import {FileError, readFileError} from './fileErrors';
import {createStartWindow} from './startWindow';
import {createTurns} from './turns';

import type {DownloadFileI} from './downloadFile';

export interface FilePlaceI {
    column: string;
    rowId: number | string;
    tableKey: string;
}

export interface LoadedPictureI {
    bytes: ArrayBuffer;
    height: number;
    type: PictureHeaderI['type'];
    width: number;
}

export interface FileReaderI {
    loadIcon: (signal: AbortSignal) => Promise<LoadedPictureI>;
    loadPicture: (place: FilePlaceI, signal: AbortSignal) => Promise<LoadedPictureI>;
    loadSavedFile: (place: FilePlaceI, signal: AbortSignal) => Promise<DownloadFileI>;
    stop: () => void;
}

type SendType = (signal: AbortSignal) => Promise<Response>;

interface PictureRequestI {
    abortController: AbortController;
    failureCount: number;
    pauseCount: number;
    pauseEndTime: number;
    pausesAll: boolean;
    reject: (error: unknown) => void;
    resolve: (picture: LoadedPictureI) => void;
    send: SendType;
}

const FIRST_PAUSE_TIME = 2000;
const FULL_SIGNATURE_LENGTH = 12;
const MAXIMUM_OPEN_PICTURES = 500;
const MAXIMUM_PAUSE_TIME = 60_000;
const MAXIMUM_PICTURE_TIME = 120_000;
const MAXIMUM_RUNNING_PICTURES = 3;
const MAXIMUM_WAITING_ICONS = 500;
const MAXIMUM_WAITING_SAVED_FILES = 10;
const NOT_LOADED_MESSAGE = 'The picture could not be loaded';
const PICTURES_PER_SECOND = 8;
const SAVED_FILE_TIME = 150_000;
const TOO_MANY_SAVED_FILES_MESSAGE = 'Too many files are waiting to be loaded. Try again in a moment.';

const EXTENDED_NAME = /^UTF-8'[^']*'(.+)$/i;
const HEADER_PARAMETER = /;\s*([^\s=;]+)\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]*))/g;

export function createFileReader(instanceId: string): FileReaderI {
    const instanceUrl = getInstanceUrl(instanceId);

    const url = `${instanceUrl}/files`;

    const iconAbortController = new AbortController();
    const pictureRequests = new Set<PictureRequestI>();
    const runningRequests = new Set<PictureRequestI>();
    const savedFileTurns = createTurns();
    const startWindow = createStartWindow(PICTURES_PER_SECOND);

    let failureCount = 0;
    let icon: Promise<LoadedPictureI> | undefined;
    let isIconFailureLogged = false;
    let isStopped = false;
    let pauseCount = 0;
    let pauseEndTime = 0;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;
    let waitingIconCount = 0;

    const pauseAll = (request: PictureRequestI, retryTime = 0) => {
        if (request.pauseCount === pauseCount) {
            failureCount++;
            pauseCount++;
        }

        pauseEndTime = Math.max(pauseEndTime, getPauseEndTime(failureCount, retryTime));
    };

    const pauseOne = (request: PictureRequestI, retryTime = 0) => {
        request.failureCount++;

        request.pauseEndTime = getPauseEndTime(request.failureCount, retryTime);
    };

    const receiveRefusal = async (request: PictureRequestI, response: Response) => {
        const {status} = response;

        if (status === 408 || status === 429) {
            pauseAll(request, getRetryTime(response));
        } else if (status >= 500) {
            pauseOne(request, getRetryTime(response));
        } else {
            failureCount = 0;

            request.reject(await readFileError(response));
        }
    };

    const findNextRequest = (now: number) => {
        let waitTime = MAXIMUM_PAUSE_TIME;

        for (const request of pictureRequests) {
            if (runningRequests.has(request)) {
                continue;
            }

            if (request.pauseEndTime <= now) {
                return {nextRequest: request, waitTime: 0};
            }

            waitTime = Math.min(waitTime, request.pauseEndTime - now);
        }

        return {nextRequest: undefined, waitTime};
    };

    const run = async (request: PictureRequestI) => {
        runningRequests.add(request);

        request.pauseCount = pauseCount;

        try {
            const response = await request.send(request.abortController.signal);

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
            } else if (pictureRequests.has(request) && request.pausesAll) {
                pauseAll(request);
            } else if (pictureRequests.has(request)) {
                pauseOne(request);
            }
        } finally {
            runningRequests.delete(request);

            startNext();
        }
    };

    const startNext = () => {
        clearTimeout(timeoutId);

        while (
            !isStopped &&
            runningRequests.size < MAXIMUM_RUNNING_PICTURES &&
            runningRequests.size < pictureRequests.size
        ) {
            const now = performance.now();

            const sharedWaitTime = Math.max(startWindow.getWaitTime(), pauseEndTime - now);

            const {nextRequest, waitTime} =
                sharedWaitTime > 0 ? {nextRequest: undefined, waitTime: sharedWaitTime} : findNextRequest(now);

            if (!nextRequest) {
                timeoutId = setTimeout(startNext, Math.min(Math.ceil(waitTime), MAXIMUM_PAUSE_TIME));

                return;
            }

            startWindow.take();

            void run(nextRequest);
        }
    };

    const resumeAll = () => {
        pauseEndTime = 0;

        pictureRequests.forEach((request) => {
            request.pauseEndTime = 0;
        });

        startNext();
    };

    const requestPicture = (send: SendType, signal: AbortSignal, pausesAll: boolean) =>
        new Promise<LoadedPictureI>((resolve, reject) => {
            if (pictureRequests.size >= MAXIMUM_OPEN_PICTURES) {
                reject(new FileError(NOT_LOADED_MESSAGE, true));

                return;
            }

            const end = () => {
                clearTimeout(endTimeoutId);

                signal.removeEventListener('abort', cancel);

                pictureRequests.delete(request);
                runningRequests.delete(request);
            };

            const request: PictureRequestI = {
                abortController: new AbortController(),
                failureCount: 0,
                pauseCount: 0,
                pauseEndTime: 0,
                pausesAll,
                reject: (error) => {
                    end();

                    reject(error);
                },
                resolve: (picture) => {
                    end();

                    resolve(picture);
                },
                send,
            };

            const giveUp = (error: unknown) => {
                request.reject(error);

                request.abortController.abort();

                startNext();
            };

            const cancel = () => giveUp(signal.reason);

            const endTimeoutId = setTimeout(
                () => giveUp(new FileError(NOT_LOADED_MESSAGE, true)),
                MAXIMUM_PICTURE_TIME
            );

            signal.addEventListener('abort', cancel, {once: true});

            pictureRequests.add(request);

            startNext();
        });

    const requestIcon = () => {
        const requestedIcon = requestPicture(
            (signal) => fetch(`${instanceUrl}/icon`, {credentials: 'same-origin', method: 'GET', signal}),
            iconAbortController.signal,
            false
        );

        requestedIcon.catch((error: unknown) => {
            if (!iconAbortController.signal.aborted && !isIconFailureLogged) {
                isIconFailureLogged = true;

                console.warn(
                    `The icon of the app could not be loaded: ${error instanceof Error ? error.message : 'unknown'}`
                );
            }

            if (!(error instanceof FileError) || error.canRetry) {
                icon = undefined;
            }
        });

        return requestedIcon;
    };

    const loadIcon = async (signal: AbortSignal) => {
        if (waitingIconCount >= MAXIMUM_WAITING_ICONS) {
            throw new FileError(NOT_LOADED_MESSAGE, true);
        }

        waitingIconCount++;

        try {
            icon ??= requestIcon();

            const {bytes, ...header} = await waitUnlessAborted(icon, signal);

            return {...header, bytes: bytes.slice(0)};
        } finally {
            waitingIconCount--;
        }
    };

    const loadPicture = (place: FilePlaceI, signal: AbortSignal) =>
        requestPicture((requestSignal) => postJson(url, toBody(place, 'SHOW'), requestSignal), signal, true);

    const receiveSavedFile = async (place: FilePlaceI, signal: AbortSignal) => {
        const body = toBody(place, 'SAVE');

        let response: Response;

        try {
            response = await repeatWhileBusy(() => postJson(url, body, signal), {signal});

            if (response.ok) {
                const blob = await response.blob();

                return {
                    blob: blob.slice(0, blob.size, 'application/octet-stream'),
                    name: readFileName(response.headers.get('Content-Disposition') ?? ''),
                };
            }
        } catch {
            throw new FileError(NOT_RECEIVED_MESSAGE, true);
        }

        throw await readFileError(response);
    };

    const loadSavedFile = async (place: FilePlaceI, signal: AbortSignal) => {
        if (savedFileTurns.getWaitingCount() >= MAXIMUM_WAITING_SAVED_FILES) {
            throw new FileError(TOO_MANY_SAVED_FILES_MESSAGE, true);
        }

        return await savedFileTurns.run(
            () =>
                runWithTimeLimit((limitedSignal) => receiveSavedFile(place, limitedSignal), {
                    createError: () => new FileError(NOT_RECEIVED_MESSAGE, true),
                    signal,
                    time: SAVED_FILE_TIME,
                }),
            signal
        );
    };

    window.addEventListener('online', resumeAll);

    return {
        loadIcon,
        loadPicture,
        loadSavedFile,
        stop: () => {
            isStopped = true;

            iconAbortController.abort();

            clearTimeout(timeoutId);

            window.removeEventListener('online', resumeAll);
        },
    };
}

function getPauseEndTime(failureCount: number, retryTime: number) {
    const pauseTime = Math.min(FIRST_PAUSE_TIME * 2 ** (failureCount - 1), MAXIMUM_PAUSE_TIME);

    return performance.now() + Math.max(pauseTime, retryTime);
}

function hasPictureSignature(chunks: Uint8Array[]) {
    const signature = String.fromCharCode(...joinChunks(chunks).subarray(0, FULL_SIGNATURE_LENGTH));

    return (
        signature.startsWith('\x89PNG\r\n\x1a\n') ||
        signature.startsWith('\xff\xd8\xff') ||
        (signature.startsWith('RIFF') && signature.endsWith('WEBP'))
    );
}

function joinChunks(chunks: Uint8Array[]) {
    const bytes = new Uint8Array(chunks.reduce((size, chunk) => size + chunk.length, 0));

    let offset = 0;

    for (const chunk of chunks) {
        bytes.set(chunk, offset);

        offset += chunk.length;
    }

    return bytes;
}

function readFileName(contentDisposition: string) {
    const names = new Map<string, string>();

    for (const [, parameter, quotedValue, value] of contentDisposition.matchAll(HEADER_PARAMETER)) {
        names.set(parameter.toLowerCase(), quotedValue?.replace(/\\(.)/g, '$1') ?? value.trim());
    }

    const [, encodedName] = EXTENDED_NAME.exec(names.get('filename*') ?? '') ?? [];

    if (encodedName) {
        try {
            return decodeURIComponent(encodedName);
        } catch {
            return names.get('filename') || DEFAULT_NAME;
        }
    }

    return names.get('filename') || DEFAULT_NAME;
}

async function readPicture(response: Response): Promise<LoadedPictureI> {
    const reader = response.body?.getReader();

    const chunks: Uint8Array[] = [];

    let isSignatureRead = false;
    let size = 0;

    while (reader) {
        const {done, value} = await reader.read();

        if (done) {
            break;
        }

        chunks.push(value);

        size += value.length;

        const canReadSignature = size >= FULL_SIGNATURE_LENGTH;

        if (size > MAXIMUM_SHOWN_BYTES || (canReadSignature && !isSignatureRead && !hasPictureSignature(chunks))) {
            void reader.cancel().catch(() => undefined);

            throw new FileError(NOT_LOADED_MESSAGE, false);
        }

        isSignatureRead = canReadSignature;
    }

    const bytes = joinChunks(chunks);

    const header = readPictureHeader(bytes);

    if (typeof header !== 'object' || !isShownPicture(header, size)) {
        throw new FileError(NOT_LOADED_MESSAGE, false);
    }

    const {height, type, width} = header;

    return {bytes: bytes.buffer, height, type, width};
}

function toBody({column, rowId, tableKey}: FilePlaceI, purpose: 'SAVE' | 'SHOW') {
    return JSON.stringify({column, key: tableKey, purpose, rowId});
}

function waitUnlessAborted<ValueType>(value: Promise<ValueType>, signal: AbortSignal) {
    return new Promise<ValueType>((resolve, reject) => {
        const cancel = () => reject(signal.reason);

        signal.addEventListener('abort', cancel, {once: true});

        value.then(resolve, reject).finally(() => signal.removeEventListener('abort', cancel));
    });
}
