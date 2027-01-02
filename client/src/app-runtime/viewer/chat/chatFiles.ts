import {prepareChatFile} from '../../shared/chatFiles';
import {getCsrfHeader, getInstanceUrl} from '../callSender';
import {isRecord} from '../frameCalls';
import {sendFile} from '../uploadSender';

import type {ChatFileI, ChatFileLimitsI} from '../../shared/chat/chatTypes';

export interface ChatFileUploadI {
    agentKey: string;
    file: File;
    instanceId: string;
    limits: ChatFileLimitsI;
}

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

    const {file: preparedFile, maxFileSizeBytes} = await prepareChatFile(
        file,
        maxPictureSizeBytes,
        maxTextSizeBytes,
        signal
    );

    return await sendFile(
        {
            file: preparedFile,
            maxFileSizeBytes,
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
