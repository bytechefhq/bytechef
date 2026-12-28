import {FileError, notReceivedError, readFileError, serviceFailedError} from './fileErrors';
import {type FilePlaceI, type FileRequestI, repeatRequest, requestContent} from './requests';
import {createTurns, untilAborted} from './turns';

interface SavedFileI {
    blob: Blob;
    name: string;
}

const ADDRESS_LIFETIME = 60_000;

const DEFAULT_NAME = 'download';

const EXTENDED_NAME = /^UTF-8'[^']*'(.+)$/i;

const HEADER_PARAMETER = /;\s*([^\s=;]+)\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]*))/g;

const INVISIBLE_CHARACTERS = /[\p{Cc}\p{Cs}\u061c\u200b\u200e\u200f\u2028-\u202e\u2066-\u2069\ufeff]/gu;

const MAX_WAITING_FILES = 10;

const RESERVED_CHARACTERS = /[/\\:*?"<>|]/g;

const SAVED_FILE_TIME = 150_000;

const TOO_MANY_FILES_MESSAGE = 'Too many files are waiting to be loaded. Try again in a moment.';

const savedFileTurns = createTurns();

/**
 * Loads the file of a row and lets the browser save it. It never opens in the app, so a web page that somebody uploaded
 * can't run there. Fails with a `FileError`, or with the reason of the `signal`.
 */
export async function saveFile({
    column,
    rowId,
    signal = new AbortController().signal,
    tableKey,
}: FileRequestI): Promise<void> {
    signal.throwIfAborted();

    if (savedFileTurns.getWaitingCount() >= MAX_WAITING_FILES) {
        throw new FileError(TOO_MANY_FILES_MESSAGE, {canRetry: true});
    }

    const abortController = new AbortController();

    const cancel = () => abortController.abort(signal.reason);

    const load = async () => {
        const timeoutId = setTimeout(() => abortController.abort(notReceivedError()), SAVED_FILE_TIME);

        try {
            return await loadFile({column, rowId, tableKey}, abortController.signal);
        } finally {
            clearTimeout(timeoutId);
        }
    };

    signal.addEventListener('abort', cancel, {once: true});

    try {
        offerFile(await untilAborted(savedFileTurns.run(load, abortController.signal), abortController.signal));
    } finally {
        signal.removeEventListener('abort', cancel);
    }
}

async function loadFile(place: FilePlaceI, signal: AbortSignal): Promise<SavedFileI> {
    let response: Response;

    try {
        response = await repeatRequest(() => requestContent(place, 'SAVE', signal), signal);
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

        return {blob, name: cleanName(readName(contentDisposition)) || DEFAULT_NAME};
    } catch {
        throw notReceivedError();
    }
}

function cleanName(name: string): string {
    const visibleName = name.replace(INVISIBLE_CHARACTERS, '');

    return visibleName.replace(RESERVED_CHARACTERS, '_').trim();
}

function offerFile({blob, name}: SavedFileI): void {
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
