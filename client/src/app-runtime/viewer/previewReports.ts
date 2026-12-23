import {getCookie} from '@/shared/util/cookie-utils';

import {CallError, INSTANCES_URL, SessionEndedError, UnreachableError} from './callSender';

import type {AppEndI, AppReportI} from './appSession';
import type {CompileErrorI} from './compileSource';

export interface PreviewErrorI {
    code?: string;
    column?: number;
    detail?: string;
    line?: number;
    place: 'BUDGET' | 'CALL' | 'COMPILE' | 'RENDER' | 'RUNTIME';
}

export interface PreviewReportI {
    errors: PreviewErrorI[];
    sha256: string;
    state: 'ENDED' | 'FAILED' | 'RUNNING';
}

export interface PreviewReportsI {
    open: (sha256: string) => void;
    reportCallError: (error: Error) => void;
    reportCompileError: (compileError: CompileErrorI) => void;
    reportEnd: (end: AppEndI) => void;
    reportError: (report: AppReportI) => void;
    reportRendered: () => void;
}

const MAXIMUM_DETAIL_LENGTH = 500;
const MAXIMUM_ERRORS = 10;
const REPORT_INTERVAL = 5000;
const REQUEST_TIMEOUT = 10_000;

export function createPreviewReports(instanceId: string): PreviewReportsI {
    let errors: PreviewErrorI[] = [];
    let isSending = false;
    let isWaiting = false;
    let sha256 = '';
    let state: PreviewReportI['state'] | undefined;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const cancelTimeout = () => {
        clearTimeout(timeoutId);

        timeoutId = undefined;
    };

    const send = async () => {
        cancelTimeout();

        if (!state) {
            return;
        }

        if (isSending) {
            isWaiting = true;

            return;
        }

        isSending = true;

        await postReport(instanceId, {errors, sha256, state});

        isSending = false;

        if (isWaiting) {
            isWaiting = false;

            void send();
        }
    };

    const changeState = (newState: PreviewReportI['state']) => {
        state = newState;

        void send();
    };

    const isKnown = (error: PreviewErrorI) => {
        const errorKey = JSON.stringify(error);

        return errors.some((knownError) => JSON.stringify(knownError) === errorKey);
    };

    const fail = (error: PreviewErrorI) => {
        const isNew = errors.length < MAXIMUM_ERRORS && !isKnown(error);

        if (isNew) {
            errors = [...errors, error];
        }

        if (state !== 'FAILED') {
            changeState('FAILED');
        } else if (isNew) {
            timeoutId ??= setTimeout(() => void send(), REPORT_INTERVAL);
        }
    };

    return {
        open: (newSha256) => {
            if (newSha256 === sha256) {
                return;
            }

            cancelTimeout();

            errors = [];
            isWaiting = false;
            sha256 = newSha256;
            state = undefined;
        },
        reportCallError: (error) => {
            if (!(error instanceof SessionEndedError) && !(error instanceof UnreachableError)) {
                fail({
                    ...(error instanceof CallError && error.code && {code: error.code}),
                    detail: cutDetail(error.message),
                    place: 'CALL',
                });
            }
        },
        reportCompileError: ({column, error, line}) =>
            fail({...(line && {column, line}), detail: cutDetail(error), place: 'COMPILE'}),
        reportEnd: ({budget, type}) => {
            const error: PreviewErrorI = {code: budget || type, place: 'BUDGET'};

            if (!isKnown(error)) {
                errors = [...errors.slice(0, MAXIMUM_ERRORS - 1), error];
            }

            changeState('ENDED');
        },
        reportError: ({kind, line, message, where}) => {
            const isRenderError = kind === 'renderError' || where === 'render';

            fail({
                ...(!isRenderError && where && {code: where}),
                detail: cutDetail(message),
                ...(line && {line}),
                place: isRenderError ? 'RENDER' : 'RUNTIME',
            });
        },
        reportRendered: () => {
            if (!state) {
                changeState('RUNNING');
            }
        },
    };
}

function cutDetail(detail: string) {
    return detail.slice(0, MAXIMUM_DETAIL_LENGTH);
}

async function postReport(instanceId: string, report: PreviewReportI) {
    const abortController = new AbortController();

    const timeoutId = setTimeout(() => abortController.abort(), REQUEST_TIMEOUT);

    try {
        await fetch(`${INSTANCES_URL}/${instanceId}/preview-reports`, {
            body: JSON.stringify(report),
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
            method: 'POST',
            signal: abortController.signal,
        });
    } catch {
        return;
    } finally {
        clearTimeout(timeoutId);
    }
}
