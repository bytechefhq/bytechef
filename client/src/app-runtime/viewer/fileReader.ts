import {getInstanceUrl, getRetryTime, postJson, repeatWhileBusy} from './callSender';
import {FileError, NOT_RECEIVED_MESSAGE, readFileError} from './fileErrors';
import {type PictureHeaderI, isShownPicture, readPictureHeader} from './pictureHeader';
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
    loadPicture: (place: FilePlaceI, signal: AbortSignal) => Promise<LoadedPictureI>;
    loadSavedFile: (place: FilePlaceI, signal: AbortSignal) => Promise<DownloadFileI>;
    stop: () => void;
}

interface PictureRequestI {
    abortController: AbortController;
    failureCount: number;
    isRunning: boolean;
    pauseCount: number;
    pauseEndTime: number;
    place: FilePlaceI;
    reject: (error: unknown) => void;
    resolve: (picture: LoadedPictureI) => void;
}

const DEFAULT_NAME = 'download';
const FIRST_PAUSE_TIME = 2000;
const FULL_SIGNATURE_LENGTH = 12;
const MAXIMUM_PAUSE_TIME = 60_000;
const MAXIMUM_PICTURE_TIME = 120_000;
const MAXIMUM_PICTURES = 3;
const MAXIMUM_SHOWN_BYTES = 5 * 1024 * 1024;
const NOT_LOADED_MESSAGE = 'The picture could not be loaded';
const PICTURES_PER_SECOND = 8;

const EXTENDED_NAME = /^UTF-8'[^']*'(.+)$/i;
const HEADER_PARAMETER = /;\s*([^\s=;]+)\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]*))/g;

export function createFileReader(instanceId: string): FileReaderI {
    const url = `${getInstanceUrl(instanceId)}/files`;

    const pictureRequests = new Set<PictureRequestI>();
    const savedFileTurns = createTurns();
    const startWindow = createStartWindow(PICTURES_PER_SECOND);

    let failureCount = 0;
    let isStopped = false;
    let pauseCount = 0;
    let pauseEndTime = 0;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const pauseAll = (request: PictureRequestI, retryTime = 0) => {
        if (request.pauseCount === pauseCount) {
            failureCount++;
            pauseCount++;
        }

        pauseEndTime = Math.max(pauseEndTime, getPauseEndTime(failureCount, retryTime));
    };

    const pauseOne = (request: PictureRequestI, retryTime: number) => {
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

    const run = async (request: PictureRequestI) => {
        request.isRunning = true;
        request.pauseCount = pauseCount;

        try {
            const response = await postJson(url, toBody(request.place, 'SHOW'), request.abortController.signal);

            if (response.ok) {
                const picture = await readPicture(response);

                failureCount = 0;

                request.resolve(picture);
            } else {
                await receiveRefusal(request, response);
            }
        } catch (error) {
            if (error instanceof FileError) {
                request.reject(error);
            } else if (pictureRequests.has(request)) {
                pauseAll(request);
            }
        } finally {
            request.isRunning = false;

            startNext();
        }
    };

    const startNext = () => {
        clearTimeout(timeoutId);

        while (!isStopped) {
            const requests = [...pictureRequests];

            const waitingRequests = requests.filter(({isRunning}) => !isRunning);

            if (waitingRequests.length === 0 || requests.length - waitingRequests.length >= MAXIMUM_PICTURES) {
                return;
            }

            const now = performance.now();

            const firstPauseEndTime = Math.min(...waitingRequests.map((request) => request.pauseEndTime));

            const waitTime = Math.max(startWindow.getWaitTime(), pauseEndTime - now, firstPauseEndTime - now);

            if (waitTime > 0) {
                timeoutId = setTimeout(startNext, Math.min(Math.ceil(waitTime), MAXIMUM_PAUSE_TIME));

                return;
            }

            const nextRequest = waitingRequests.find((request) => request.pauseEndTime <= now);

            if (!nextRequest) {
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

    const loadPicture = (place: FilePlaceI, signal: AbortSignal) =>
        new Promise<LoadedPictureI>((resolve, reject) => {
            const end = () => {
                clearTimeout(endTimeoutId);

                signal.removeEventListener('abort', cancel);

                pictureRequests.delete(request);
            };

            const request: PictureRequestI = {
                abortController: new AbortController(),
                failureCount: 0,
                isRunning: false,
                pauseCount: 0,
                pauseEndTime: 0,
                place,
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

            const cancel = () => giveUp(signal.reason);

            const endTimeoutId = setTimeout(
                () => giveUp(new FileError(NOT_LOADED_MESSAGE, true)),
                MAXIMUM_PICTURE_TIME
            );

            signal.addEventListener('abort', cancel, {once: true});

            pictureRequests.add(request);

            startNext();
        });

    const loadSavedFile = (place: FilePlaceI, signal: AbortSignal) =>
        savedFileTurns.run(async () => {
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
        }, signal);

    window.addEventListener('online', resumeAll);

    return {
        loadPicture,
        loadSavedFile,
        stop: () => {
            isStopped = true;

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
