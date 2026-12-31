import {toStoredFileName} from '../generated/pictures/fileNames';
import {FileError, notReceivedError, readFileError, serviceFailedError, withFileErrors} from './fileErrors';
import {type FileRequestI, repeatRequest, requestContent} from './requests';
import {createTurns, untilAborted} from './turns';

interface DownloadedFileI {
    blob: Blob;
    name: string;
}

type RequestFileType = (signal: AbortSignal) => Promise<Response>;

const ADDRESS_LIFETIME = 60_000;

const EXTENDED_NAME = /^UTF-8'[^']*'(.+)$/i;

const HEADER_PARAMETER = /;\s*([^\s=;]+)\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]*))/g;

const MAX_WAITING_DOWNLOADS = 10;

const DOWNLOAD_TIME = 150_000;

const TOO_MANY_FILES_MESSAGE = 'Too many files are waiting to be loaded. Try again in a moment.';

const downloadTurns = createTurns();

/** Loads the file of a row and lets the browser save it. */
export async function downloadFile({
    column,
    rowId,
    signal = new AbortController().signal,
    tableKey,
}: FileRequestI): Promise<void> {
    await saveAttachment((downloadSignal) => requestContent({column, rowId, tableKey}, 'SAVE', downloadSignal), signal);
}

export async function saveAttachment(request: RequestFileType, signal: AbortSignal): Promise<void> {
    signal.throwIfAborted();

    if (downloadTurns.getWaitingCount() >= MAX_WAITING_DOWNLOADS) {
        throw new FileError(TOO_MANY_FILES_MESSAGE, {canRetry: true});
    }

    const abortController = new AbortController();

    const cancel = () => abortController.abort(signal.reason);

    const load = async () => {
        const timeoutId = setTimeout(() => abortController.abort(notReceivedError()), DOWNLOAD_TIME);

        try {
            return await loadFile(request, abortController.signal);
        } finally {
            clearTimeout(timeoutId);
        }
    };

    signal.addEventListener('abort', cancel, {once: true});

    try {
        await withFileErrors(async () => {
            offerFile(await untilAborted(downloadTurns.run(load, abortController.signal), abortController.signal));
        }, signal);
    } finally {
        signal.removeEventListener('abort', cancel);
    }
}

async function loadFile(request: RequestFileType, signal: AbortSignal): Promise<DownloadedFileI> {
    let response: Response;

    try {
        response = await repeatRequest(() => request(signal), signal);
    } catch {
        throw notReceivedError();
    }

    if (!response.ok) {
        throw await readFileError(response);
    }

    const contentDisposition = response.headers.get('Content-Disposition') ?? '';

    if (!/^attachment\s*(;|$)/i.test(contentDisposition)) {
        throw serviceFailedError();
    }

    try {
        const blob = new Blob([await response.arrayBuffer()], {type: 'application/octet-stream'});

        return {blob, name: toStoredFileName(readName(contentDisposition))};
    } catch {
        throw notReceivedError();
    }
}

function offerFile({blob, name}: DownloadedFileI): void {
    const address = URL.createObjectURL(blob);
    const link = document.createElement('a');

    link.download = name;
    link.href = address;

    link.click();

    setTimeout(() => URL.revokeObjectURL(address), ADDRESS_LIFETIME);
}

function readName(contentDisposition: string): string {
    const names = new Map<string, string>();

    for (const [, parameter = '', quotedValue, value = ''] of contentDisposition.matchAll(HEADER_PARAMETER)) {
        names.set(parameter.toLowerCase(), quotedValue?.replace(/\\(.)/g, '$1') ?? value.trim());
    }

    const plainName = names.get('filename') ?? '';

    const [, encodedName] = EXTENDED_NAME.exec(names.get('filename*') ?? '') ?? [];

    if (encodedName === undefined) {
        return plainName;
    }

    try {
        return decodeURIComponent(encodedName);
    } catch {
        return plainName;
    }
}
