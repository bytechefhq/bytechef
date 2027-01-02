import {prepareFile} from '../../shared/prepareFile';
import {getCsrfHeader, getInstanceUrl} from '../callSender';
import {FileError} from '../fileErrors';
import {isRecord} from '../frameCalls';
import {sendFile} from '../uploadSender';

import type {ChatFileI, ChatFileLimitsI} from '../../shared/chat/chatTypes';

export interface ChatFileUploadI {
    agentKey: string;
    file: File;
    instanceId: string;
    limits: ChatFileLimitsI;
}

export const ACCEPTED_FILES = '.txt,.md,.csv,image/jpeg,image/png,image/webp';
export const MISSING_FILE_TEXT = 'This file is no longer available. Remove it and add it again.';

const TEXT_NAME = /\.(?:csv|md|txt)$/i;
const UNSUPPORTED_TEXT = 'Only JPEG and PNG pictures, text files and CSV files can be sent.';

export async function deleteChatFile(instanceId: string, fileId: string) {
    await fetch(getChatFileUrl(instanceId, fileId), {
        credentials: 'same-origin',
        headers: getCsrfHeader(),
        method: 'DELETE',
    });
}

export function downloadChatFile(instanceId: string, {id, name}: ChatFileI) {
    const link = document.createElement('a');

    link.download = name;
    link.href = getChatFileUrl(instanceId, id);

    link.click();
}

export async function uploadChatFile(
    {agentKey, file, instanceId, limits}: ChatFileUploadI,
    onProgress: (percent: number) => void,
    signal: AbortSignal
): Promise<ChatFileI> {
    const {maxPictureSizeBytes, maxTextSizeBytes} = limits;

    const preparedFile = await prepareFile(file, false, maxPictureSizeBytes, signal);

    signal.throwIfAborted();

    const isPicture = preparedFile !== file;

    if (!isPicture && !TEXT_NAME.test(file.name)) {
        throw new FileError(UNSUPPORTED_TEXT, false);
    }

    return await sendFile(
        {
            file: preparedFile,
            maxFileSizeBytes: isPicture ? maxPictureSizeBytes : maxTextSizeBytes,
            readAnswer: readChatFile,
            url: `${getInstanceUrl(instanceId)}/agents/${encodeURIComponent(agentKey)}/chat-files`,
        },
        onProgress,
        signal
    );
}

function getChatFileUrl(instanceId: string, fileId: string) {
    return `${getInstanceUrl(instanceId)}/chat-files/${encodeURIComponent(fileId)}`;
}

async function readChatFile(response: Response) {
    try {
        const value: unknown = await response.json();

        return isRecord(value) && typeof value.id === 'string' ? (value as unknown as ChatFileI) : undefined;
    } catch {
        return undefined;
    }
}
