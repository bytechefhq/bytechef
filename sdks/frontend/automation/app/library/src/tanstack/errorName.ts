import {BytechefAppError} from '../core/errors';

const ERROR_NAME = /^[A-Za-z][A-Za-z_]{0,63}$/;

const UNKNOWN_NAME = 'UNKNOWN';

export function getErrorName(error: unknown): string {
    if (error instanceof BytechefAppError) {
        return ERROR_NAME.test(error.code) ? error.code : UNKNOWN_NAME;
    }

    if (!(error instanceof Error)) {
        return UNKNOWN_NAME;
    }

    const {code, name} = error as {code?: unknown; name: string};

    return (
        [code, name].find((text): text is string => typeof text === 'string' && ERROR_NAME.test(text)) ?? UNKNOWN_NAME
    );
}
