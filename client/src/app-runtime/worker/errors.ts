import {type ErrorMessageI, type ErrorPlaceType, PROTOCOL_VERSION} from './protocol';

export const UNREADABLE_ANSWER_MESSAGE = 'The server sent an answer the app cannot read.';

const MAXIMUM_ERRORS_PER_WINDOW = 10;
const MAXIMUM_MESSAGE_LENGTH = 2000;
const STACK_FRAME_PATTERN = /([^\s(@]+):(\d+):\d+\)?$/;
const WINDOW_LENGTH = 60_000;

const reportedErrors = new Set<string>();

let firstAppLine = Infinity;
let windowStartedAt = -Infinity;

export function getErrorMessage(error: unknown) {
    try {
        return (error instanceof Error && error.message) || String(error);
    } catch {
        return 'Unknown error';
    }
}

export function setFirstAppLine(line: number) {
    firstAppLine = line;
}

export function reportError(error: unknown, where: ErrorPlaceType) {
    const errorMessage: ErrorMessageI = {
        kind: 'error',
        message: getErrorMessage(error).slice(0, MAXIMUM_MESSAGE_LENGTH),
        version: PROTOCOL_VERSION,
        where,
    };

    const line = findAppLine(error);

    if (line !== undefined) {
        errorMessage.line = line;
    }

    const now = performance.now();

    if (now - windowStartedAt >= WINDOW_LENGTH) {
        windowStartedAt = now;

        reportedErrors.clear();
    }

    const errorKey = JSON.stringify(errorMessage);

    if (reportedErrors.has(errorKey) || reportedErrors.size >= MAXIMUM_ERRORS_PER_WINDOW) {
        return;
    }

    reportedErrors.add(errorKey);

    self.postMessage(errorMessage);
}

function findAppLine(error: unknown) {
    if (!(error instanceof Error) || typeof error.stack !== 'string') {
        return undefined;
    }

    for (const stackLine of error.stack.split('\n')) {
        const [, url, line] = STACK_FRAME_PATTERN.exec(stackLine) || [];

        if (url === self.location.href && Number(line) >= firstAppLine) {
            return Number(line) - firstAppLine + 1;
        }
    }

    return undefined;
}
