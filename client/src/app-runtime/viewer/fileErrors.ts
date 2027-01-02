import {CallError, type SessionEndedError, readError} from './callSender';

export const NOT_RECEIVED_MESSAGE = 'The file was not received completely. Please try again.';

const FULL_STORAGE_STATUS = 507;
const NOT_RECEIVED_CODE = 'APP_FILE_NOT_RECEIVED';
const REFUSED_SIZE_MESSAGE = 'The server does not accept a file of this size. Ask the person who runs your ByteChef.';
const REFUSED_SIZE_STATUS = 413;

export class FileError extends CallError {
    constructor(
        message: string,
        readonly canRetry: boolean,
        code?: string
    ) {
        super(message, code);
    }
}

export function isNotReceived(status: number, code?: string): boolean {
    return status === 408 || code === NOT_RECEIVED_CODE;
}

export async function readFileError(response: Response): Promise<FileError | SessionEndedError> {
    const {status} = response;

    if (isNotReceived(status)) {
        return new FileError(NOT_RECEIVED_MESSAGE, true);
    }

    const error = await readError(response);

    if (!(error instanceof CallError)) {
        return error;
    }

    const {code, message} = error;

    if (isNotReceived(status, code)) {
        return new FileError(NOT_RECEIVED_MESSAGE, true, code);
    }

    if (status === REFUSED_SIZE_STATUS && !code) {
        return new FileError(REFUSED_SIZE_MESSAGE, false);
    }

    return new FileError(message, status === 429 || (status >= 500 && status !== FULL_STORAGE_STATUS), code);
}
