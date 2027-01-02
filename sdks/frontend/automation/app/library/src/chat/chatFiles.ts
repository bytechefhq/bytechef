import {saveAttachment} from '../files/downloads';
import {FileError, notReceivedError, readFileError, serviceFailedError, withFileErrors} from '../files/fileErrors';
import {fetchFile, repeatRequest} from '../files/requests';
import {postFile} from '../files/sendFile';
import {SessionEndedError} from '../generated/chat/callErrors';
import type {ChatFileI, ChatFileLimitsI} from '../generated/chat/chatTypes';
import {prepareChatFile} from '../generated/pictures/chatFiles';
import {getFileProblem} from '../generated/pictures/fileChecks';
import {PictureError} from '../generated/pictures/preparePicture';
import {runWithTimeLimit} from '../generated/pictures/timeLimit';

export interface ChatFileClientI {
    download: (fileId: string, signal: AbortSignal) => Promise<void>;
    remove: (fileId: string) => Promise<void>;
    upload: (
        file: File,
        limits: ChatFileLimitsI,
        onProgress: (percent: number) => void,
        signal: AbortSignal
    ) => Promise<ChatFileI>;
}

const RENEWAL_TIME = 30_000;

async function readChatFile(response: Response): Promise<ChatFileI> {
    let file: Partial<ChatFileI> | null;

    try {
        file = (await response.json()) as Partial<ChatFileI> | null;
    } catch {
        file = null;
    }

    if (typeof file?.id !== 'string' || typeof file.name !== 'string' || typeof file.size !== 'number') {
        throw serviceFailedError();
    }

    return file as ChatFileI;
}

async function renewSignIn(filesUrl: string): Promise<Response> {
    const request = async () => {
        try {
            return await fetch(filesUrl, {
                credentials: 'same-origin',
                headers: {'X-ByteChef-File-Upload': '1'},
                redirect: 'manual',
            });
        } catch {
            throw notReceivedError();
        }
    };

    return await runWithTimeLimit(request, {
        createError: () => notReceivedError(),
        signal: new AbortController().signal,
        time: RENEWAL_TIME,
    });
}

async function withSessionEnd<ValueType>(action: () => Promise<ValueType>, signal: AbortSignal): Promise<ValueType> {
    try {
        return await withFileErrors(action, signal);
    } catch (error) {
        throw error instanceof FileError && error.needsSignIn ? new SessionEndedError(error.message) : error;
    }
}

export function createChatFileClient(agentKey: string, basePath: string): ChatFileClientI {
    const filesUrl = `${basePath}/${encodeURIComponent(agentKey)}/files`;

    const getFileUrl = (fileId: string) => `${filesUrl}/${encodeURIComponent(fileId)}`;

    const prepare = async (
        file: File,
        {maxPictureSizeBytes, maxTextSizeBytes}: ChatFileLimitsI,
        signal: AbortSignal
    ) => {
        try {
            return await prepareChatFile(file, maxPictureSizeBytes, maxTextSizeBytes, signal);
        } catch (error) {
            throw error instanceof PictureError ? new FileError(error.message, {canRetry: error.canRetry}) : error;
        }
    };

    return {
        download: (fileId, signal) =>
            withSessionEnd(
                () => saveAttachment((downloadSignal) => fetchFile(getFileUrl(fileId), {}, downloadSignal), signal),
                signal
            ),
        remove: async (fileId) => {
            await fetch(getFileUrl(fileId), {
                credentials: 'same-origin',
                keepalive: true,
                method: 'DELETE',
                redirect: 'manual',
            });
        },
        upload: (file, limits, onProgress, signal) =>
            withSessionEnd(async () => {
                const {file: preparedFile, maxFileSizeBytes} = await prepare(file, limits, signal);

                const problem = getFileProblem(preparedFile.size, maxFileSizeBytes);

                if (problem) {
                    throw new FileError(problem);
                }

                const response = await repeatRequest(async () => {
                    const renewal = await renewSignIn(filesUrl);

                    signal.throwIfAborted();

                    return renewal.ok ? await postFile(filesUrl, preparedFile, onProgress, signal) : renewal;
                }, signal);

                if (!response.ok) {
                    throw await readFileError(response);
                }

                return await readChatFile(response);
            }, signal),
    };
}
