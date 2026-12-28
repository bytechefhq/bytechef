import {BytechefAppError} from '../core/errors';

const ERROR_NAME = /^[A-Za-z][A-Za-z_]{0,63}$/;

export function getErrorName(error: unknown): string {
    const name = error instanceof BytechefAppError ? error.code : error instanceof Error ? error.name : '';

    return ERROR_NAME.test(name) ? name : 'UNKNOWN';
}
