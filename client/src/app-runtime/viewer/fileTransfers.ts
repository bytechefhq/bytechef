import {isName, isRowId} from '../shared/callChecks';
import {readPictureHeader} from '../shared/pictureHeader';
import {MAXIMUM_PICTURE_BYTES, PictureError, UNOPENED_MESSAGE, preparePicture} from '../shared/preparePicture';
import {PROTOCOL_VERSION} from '../worker/protocol';
import {CallError, SessionEndedError} from './callSender';
import {FileError} from './fileErrors';
import {type FilePlaceI, type LoadedPictureI, createFileReader} from './fileReader';
import {runWithTimeLimit} from './timeLimit';
import {createTurns} from './turns';
import {type UploadI, checkFile, createUploadSender} from './uploadSender';

import type {FileAnswerType, FileProgressMessageI, WithoutRequestType} from '../frame/frameProtocol';
import type {DownloadFileI} from './downloadFile';

export interface FileTransfersOptionsI {
    instanceId: string;
    maxFileSizeBytes: number;
    onProblem: (error: CallError) => void;
    onSavedFile: (file: DownloadFileI) => void;
    onSavedFileEnd: () => void;
    onSavedFileStart: (cancel: () => void) => void;
    onSessionEnded: () => void;
    send: (message: FileAnswerType, transfer?: Transferable[]) => void;
}

export interface FileTransfersI {
    receive: (message: Record<string, unknown>) => void;
    stop: () => void;
}

type AnswerType = WithoutRequestType<FileAnswerType>;

type ActionType = (
    signal: AbortSignal,
    sendProgress: (percent: number, state: FileProgressMessageI['state']) => void
) => Promise<{answer: AnswerType; transfer?: Transferable[]}>;

interface ChosenFileI extends UploadI {
    pictures: boolean;
}

const FIRST_BYTES_LENGTH = 1024;
const MAXIMUM_WAITING_UPLOADS = 10;
const PREPARATION_TIME = 60_000;
const PROBLEM_CODES = ['APP_DATA_TABLE_NOT_FOUND', 'APP_DATA_TABLE_REQUEST_INVALID', 'APP_OPERATION_NOT_ALLOWED'];
const REQUEST_KINDS = ['cancelFile', 'chooseFile', 'loadIcon', 'loadPicture', 'saveFile'];

const FORMAT_MESSAGE = 'Please choose a JPEG or PNG picture';
const HEIC_MESSAGE =
    "This photo format (HEIC) can't be used here. Choose the photo from your photo library, or a JPEG or PNG picture.";
const REFUSED_MESSAGE = 'The viewer does not accept this file request.';
const TOO_MANY_UPLOADS_MESSAGE = 'Too many files are waiting to be uploaded. Try again in a moment.';
const UNREADABLE_MESSAGE = 'The file could not be read. Please choose it again.';

export function createFileTransfers({
    instanceId,
    maxFileSizeBytes,
    onProblem,
    onSavedFile,
    onSavedFileEnd,
    onSavedFileStart,
    onSessionEnded,
    send,
}: FileTransfersOptionsI): FileTransfersI {
    const abortControllers = new Map<number, AbortController>();
    const fileReader = createFileReader(instanceId);
    const sendUpload = createUploadSender(instanceId, maxFileSizeBytes);
    const uploadTurns = createTurns();

    let isStopped = false;
    let lastRequestId = -1;
    let savedFileRequestId: number | undefined;

    const answerRequest = (requestId: number, answer: AnswerType, transfer?: Transferable[]) =>
        send({...answer, requestId, version: PROTOCOL_VERSION} as FileAnswerType, transfer);

    const fail = (requestId: number, message: string, canRetry = false) =>
        answerRequest(requestId, {canRetry, kind: 'fileFailed', message});

    const run = async (requestId: number, action: ActionType) => {
        const abortController = new AbortController();

        const {signal} = abortController;

        abortControllers.set(requestId, abortController);

        try {
            const {answer, transfer} = await action(signal, (percent, state) => {
                if (!signal.aborted) {
                    answerRequest(requestId, {kind: 'fileProgress', percent, state});
                }
            });

            if (!signal.aborted) {
                answerRequest(requestId, answer, transfer);
            }
        } catch (error) {
            if (!signal.aborted) {
                receiveError(requestId, error);
            }
        } finally {
            abortControllers.delete(requestId);
        }
    };

    const receiveError = (requestId: number, error: unknown) => {
        const canRetry = (error instanceof FileError || error instanceof PictureError) && error.canRetry;

        fail(requestId, error instanceof Error ? error.message : REFUSED_MESSAGE, canRetry);

        if (error instanceof SessionEndedError) {
            onSessionEnded();
        } else if (error instanceof CallError && error.code && PROBLEM_CODES.includes(error.code)) {
            onProblem(error);
        }
    };

    const upload = ({column, file, pictures, tableKey}: ChosenFileI): ActionType => {
        return async (signal, sendProgress) => {
            checkFile(file, maxFileSizeBytes);

            if (uploadTurns.getWaitingCount() >= MAXIMUM_WAITING_UPLOADS) {
                throw new FileError(TOO_MANY_UPLOADS_MESSAGE, true);
            }

            const uploadedFile = await uploadTurns.run(async () => {
                sendProgress(0, 'preparing');

                const preparedFile = await prepareFile(file, pictures, maxFileSizeBytes, signal);

                signal.throwIfAborted();

                return await sendUpload(
                    {column, file: preparedFile, tableKey},
                    (percent) => sendProgress(percent, 'sending'),
                    signal
                );
            }, signal);

            return {answer: {kind: 'fileUploaded', upload: uploadedFile}};
        };
    };

    const sendPicture = (load: (signal: AbortSignal) => Promise<LoadedPictureI>): ActionType => {
        return async (signal) => {
            const picture = await load(signal);

            return {answer: {...picture, kind: 'pictureLoaded'}, transfer: [picture.bytes]};
        };
    };

    const cancelSavedFile = (requestId: number) => {
        abortControllers.get(requestId)?.abort();

        answerRequest(requestId, {kind: 'fileReady'});
    };

    const loadSavedFile = (requestId: number, place: FilePlaceI): ActionType => {
        return async (signal) => {
            const previousRequestId = savedFileRequestId;

            const cancel = () => {
                if (savedFileRequestId === requestId) {
                    cancelSavedFile(requestId);
                }
            };

            const end = () => {
                if (savedFileRequestId === requestId) {
                    savedFileRequestId = undefined;

                    onSavedFileEnd();
                }
            };

            savedFileRequestId = requestId;

            if (previousRequestId !== undefined) {
                cancelSavedFile(previousRequestId);
            }

            signal.addEventListener('abort', end, {once: true});

            onSavedFileStart(cancel);

            try {
                const file = await fileReader.loadSavedFile(place, signal);

                signal.throwIfAborted();

                savedFileRequestId = undefined;

                onSavedFile(file);

                return {answer: {kind: 'fileReady'}};
            } finally {
                end();
            }
        };
    };

    const toAction = (requestId: number, message: Record<string, unknown>): ActionType | undefined => {
        if (message.kind === 'chooseFile') {
            const chosenFile = toChosenFile(message);

            return chosenFile && upload(chosenFile);
        }

        if (message.kind === 'loadIcon') {
            return sendPicture(fileReader.loadIcon);
        }

        const place = toFilePlace(message);

        if (!place) {
            return undefined;
        }

        return message.kind === 'loadPicture'
            ? sendPicture((signal) => fileReader.loadPicture(place, signal))
            : loadSavedFile(requestId, place);
    };

    const receive = (message: Record<string, unknown>) => {
        const {kind, requestId} = message;

        if (isStopped || !isFileRequest(message) || !isRequestId(requestId)) {
            return;
        }

        if (kind === 'cancelFile') {
            abortControllers.get(requestId)?.abort();

            return;
        }

        const action = requestId > lastRequestId ? toAction(requestId, message) : undefined;

        lastRequestId = Math.max(lastRequestId, requestId);

        if (action) {
            void run(requestId, action);
        } else {
            fail(requestId, REFUSED_MESSAGE);
        }
    };

    const stop = () => {
        isStopped = true;

        fileReader.stop();

        abortControllers.forEach((abortController) => abortController.abort());
    };

    return {receive, stop};
}

export function isFileRequest({kind}: Record<string, unknown>): boolean {
    return typeof kind === 'string' && REQUEST_KINDS.includes(kind);
}

function isRequestId(value: unknown): value is number {
    return Number.isSafeInteger(value) && (value as number) >= 0;
}

function prepareFile(file: File, isPictures: boolean, maxFileSizeBytes: number, signal: AbortSignal) {
    let timeoutMessage = UNREADABLE_MESSAGE;

    const prepare = async (limitedSignal: AbortSignal) => {
        const header = await readHeader(file, limitedSignal);

        if (header === 'heic') {
            throw new PictureError(HEIC_MESSAGE);
        }

        if (header === 'refused' || (!header && isPictures)) {
            throw new PictureError(FORMAT_MESSAGE);
        }

        if (!header) {
            return file;
        }

        timeoutMessage = UNOPENED_MESSAGE;

        return await preparePicture(file, header, maxFileSizeBytes, limitedSignal);
    };

    return runWithTimeLimit(prepare, {
        createError: () => new PictureError(timeoutMessage, true),
        signal,
        time: PREPARATION_TIME,
    });
}

async function readHeader(file: File, signal: AbortSignal) {
    const firstBytes = await readBytes(file, FIRST_BYTES_LENGTH);

    signal.throwIfAborted();

    const firstHeader = readPictureHeader(firstBytes);

    if (!firstHeader || firstHeader === 'heic') {
        return firstHeader;
    }

    const bytes = await readBytes(file, MAXIMUM_PICTURE_BYTES);

    signal.throwIfAborted();

    return readPictureHeader(bytes);
}

async function readBytes(file: File, length: number) {
    try {
        const content = await file.slice(0, length).arrayBuffer();

        return new Uint8Array(content);
    } catch {
        throw new PictureError(UNREADABLE_MESSAGE);
    }
}

function toChosenFile({column, file, pictures, tableKey}: Record<string, unknown>): ChosenFileI | undefined {
    return isName(column) && file instanceof File && typeof pictures === 'boolean' && isName(tableKey)
        ? {column, file, pictures, tableKey}
        : undefined;
}

function toFilePlace({column, rowId, tableKey}: Record<string, unknown>): FilePlaceI | undefined {
    return isName(column) && isRowId(rowId) && isName(tableKey) ? {column, rowId, tableKey} : undefined;
}
