import {CallError} from '../shared/chat/callErrors';

export const NOT_AVAILABLE_CODE = 'NOT_AVAILABLE_WITH_SAMPLE_DATA';
export const NOT_AVAILABLE_MESSAGE = 'Not available with sample data';

const MAXIMUM_NAME_LENGTH = 100;

export function createInvalidCallError(message: string) {
    return new CallError(message, 'APP_CALL_INVALID');
}

export function createInvalidRequestError(message: string) {
    return new CallError(message, 'APP_DATA_TABLE_REQUEST_INVALID');
}

export function createNotAvailableError() {
    return new CallError(NOT_AVAILABLE_MESSAGE, NOT_AVAILABLE_CODE);
}

export function createSampleError(message: string, code: string) {
    return new CallError(message, code);
}

export function isNotAvailableError(error: unknown) {
    return error instanceof CallError && error.code === NOT_AVAILABLE_CODE;
}

export function toShownName(name: string) {
    let shownName = name.slice(0, MAXIMUM_NAME_LENGTH);

    if (shownName.length < name.length && (name.codePointAt(MAXIMUM_NAME_LENGTH - 1) as number) > 0xffff) {
        shownName = shownName.slice(0, -1);
    }

    return shownName.replace(/\p{Cc}/gu, '?');
}
