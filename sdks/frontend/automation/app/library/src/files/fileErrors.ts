import {NOT_RECEIVED_MESSAGE} from '../generated/pictures/fileChecks';
import {
    BUSY_MESSAGE,
    HOST_SIZE_MESSAGE,
    NO_ACCESS_MESSAGE,
    NO_SIGN_IN_MESSAGE,
    SERVICE_FAILED_MESSAGE,
    SIGN_IN_MESSAGE,
} from './fileTexts';

export interface FileErrorOptionsI {
    canRetry?: boolean;
    cause?: unknown;
    code?: string;
    needsSignIn?: boolean;
}

export interface RefusalI {
    code?: string;
    message?: string;
}

const CODE = /^[A-Z][A-Z_]*$/;

const FULL_STORAGE_STATUS = 507;

const NO_SIGN_IN_CODE = 'NO_SIGN_IN';

const NOT_RECEIVED_CODE = 'APP_FILE_NOT_RECEIVED';

/** A file that could not be sent or read. The `message` is a text for the person. */
export class FileError extends Error {
    /** Whether trying the same again can help. */
    readonly canRetry: boolean;
    readonly code: string | undefined;
    /** Whether the person has to sign in first, in a new tab if a filled form should stay. */
    readonly needsSignIn: boolean;

    constructor(message: string, {canRetry = false, cause, code, needsSignIn = false}: FileErrorOptionsI = {}) {
        super(message, {cause});

        this.name = 'FileError';
        this.canRetry = canRetry;
        this.code = code;
        this.needsSignIn = needsSignIn;
    }
}

export function noSignInError(message = NO_SIGN_IN_MESSAGE): FileError {
    return new FileError(message, {code: NO_SIGN_IN_CODE});
}

export function notReceivedError(message = NOT_RECEIVED_MESSAGE): FileError {
    return new FileError(message, {canRetry: true, code: NOT_RECEIVED_CODE});
}

export function serviceFailedError(code?: string): FileError {
    return new FileError(SERVICE_FAILED_MESSAGE, {canRetry: true, code});
}

export function signInError(code = 'APP_USER_REQUIRED'): FileError {
    return new FileError(SIGN_IN_MESSAGE, {canRetry: true, code, needsSignIn: true});
}

export async function withFileErrors<ValueType>(
    action: () => Promise<ValueType>,
    signal?: AbortSignal
): Promise<ValueType> {
    try {
        return await action();
    } catch (error) {
        signal?.throwIfAborted();

        throw error instanceof FileError
            ? error
            : new FileError(SERVICE_FAILED_MESSAGE, {canRetry: true, cause: error});
    }
}

export async function readRefusal(response: Response): Promise<RefusalI> {
    try {
        const copy = response.clone();
        const {code, message} = (await copy.json()) as Record<string, unknown>;

        return typeof code === 'string' && CODE.test(code) && typeof message === 'string' && message !== ''
            ? {code, message}
            : {};
    } catch {
        return {};
    }
}

export async function readFileError(response: Response): Promise<FileError> {
    const {status, type} = response;

    if (type === 'opaqueredirect') {
        return signInError();
    }

    const {code, message} = await readRefusal(response);

    if (status === 401) {
        return code === NO_SIGN_IN_CODE ? noSignInError(message) : signInError(code);
    }

    if (status === 408 || code === NOT_RECEIVED_CODE) {
        return notReceivedError();
    }

    if (status === 429) {
        return new FileError(message ?? BUSY_MESSAGE, {canRetry: true, code});
    }

    if (status === 403 && code === undefined) {
        return new FileError(NO_ACCESS_MESSAGE);
    }

    if (status === 413 && code === undefined) {
        return new FileError(HOST_SIZE_MESSAGE);
    }

    if (message !== undefined && (status < 500 || status === FULL_STORAGE_STATUS)) {
        return new FileError(message, {code});
    }

    return serviceFailedError(code);
}
