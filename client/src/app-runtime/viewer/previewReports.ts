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
    state: 'ASKING' | 'ENDED' | 'FAILED' | 'RUNNING';
}

export interface PreviewReportsI {
    close: () => void;
    open: (sha256: string) => PreviewRunI;
}

export interface PreviewRunI {
    reportAsking: () => void;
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
const RETRY_DELAY = 2000;

export function createPreviewReports(instanceId: string): PreviewReportsI {
    let currentRun: PreviewRunI | undefined;
    let isSending = false;
    let isWaiting = false;
    let report: PreviewReportI | undefined;
    let retriedReport: PreviewReportI | undefined;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const cancelTimeout = () => {
        clearTimeout(timeoutId);

        timeoutId = undefined;
    };

    const sendLater = (delay: number) => {
        timeoutId ??= setTimeout(() => void send(), delay);
    };

    const send = async () => {
        cancelTimeout();

        if (!report) {
            return;
        }

        if (isSending) {
            isWaiting = true;

            return;
        }

        const sentReport = report;

        isSending = true;

        const isTaken = await postReport(instanceId, sentReport);

        isSending = false;

        if (isWaiting) {
            isWaiting = false;

            void send();
        } else if (!isTaken && report === sentReport && retriedReport !== sentReport) {
            retriedReport = sentReport;

            sendLater(RETRY_DELAY);
        }
    };

    const close = () => {
        cancelTimeout();

        currentRun = undefined;
        isWaiting = false;
        report = undefined;
    };

    const open = (sha256: string) => {
        close();

        let errors: PreviewErrorI[] = [];

        const update = (state: PreviewReportI['state']) => {
            if (currentRun !== run) {
                return;
            }

            const isStateChanged = report?.state !== state;

            report = {errors, sha256, state};

            if (isStateChanged) {
                void send();
            } else {
                sendLater(REPORT_INTERVAL);
            }
        };

        const fail = (error: PreviewErrorI) => {
            const errorKey = JSON.stringify(error);

            const isKnown = errors.some((knownError) => JSON.stringify(knownError) === errorKey);

            if (errors.length < MAXIMUM_ERRORS && !isKnown) {
                errors = [...errors, error];

                update('FAILED');
            }
        };

        const run: PreviewRunI = {
            reportAsking: () => {
                if (!report) {
                    update('ASKING');
                }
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
                errors = [...errors.slice(0, MAXIMUM_ERRORS - 1), {code: budget || type, place: 'BUDGET'}];

                update('ENDED');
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
                if (!report) {
                    update('RUNNING');
                }
            },
        };

        currentRun = run;

        return run;
    };

    return {close, open};
}

function cutDetail(detail: string) {
    return detail.slice(0, MAXIMUM_DETAIL_LENGTH);
}

async function postReport(instanceId: string, report: PreviewReportI) {
    const abortController = new AbortController();

    const timeoutId = setTimeout(() => abortController.abort(), REQUEST_TIMEOUT);

    try {
        const {status} = await fetch(`${INSTANCES_URL}/${instanceId}/preview-reports`, {
            body: JSON.stringify(report),
            credentials: 'same-origin',
            headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
            method: 'POST',
            signal: abortController.signal,
        });

        if (status >= 400) {
            console.warn(`The server refused a report of the preview with status ${status}.`);
        }

        return status < 500;
    } catch {
        return false;
    } finally {
        clearTimeout(timeoutId);
    }
}
