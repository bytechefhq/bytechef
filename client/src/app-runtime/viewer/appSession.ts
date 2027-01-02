import {limitChatRequests} from '../shared/chatLimit';
import {type ChatRequestI, readChatRequest} from '../shared/chatRequest';
import {DOWNLOAD_TOO_LARGE_MESSAGE, type DownloadContentType, readDownload} from '../shared/download';
import {PROTOCOL_VERSION} from '../worker/protocol';
import {createCallQueue} from './callQueue';
import {CallError} from './callSender';
import {type ElementTargetType, type LocatedElementI, createElementQuestions} from './elementQuestions';
import {isFileRequest} from './fileTransfers';
import {isRecord, toCallRequest} from './frameCalls';
import {createHeartbeat} from './heartbeat';

import type {BudgetType, FileAnswerType, PointI, ViewerMessageType} from '../frame/frameProtocol';
import type {CallRequestI, ErrorPlaceType} from '../worker/protocol';
import type {FileTransfersI} from './fileTransfers';

export type AppEndType = 'budget' | 'overflow' | 'start' | 'unresponsive';

export interface AppEndI {
    budget?: BudgetType;
    type: AppEndType;
}

export interface AppReportI {
    kind: 'error' | 'renderError';
    line?: number;
    message: string;
    where?: ErrorPlaceType;
}

export interface AppSessionOptionsI {
    container: HTMLElement;
    createFileTransfers: (send: (message: FileAnswerType, transfer?: Transferable[]) => void) => FileTransfersI;
    frameDocument: string;
    onCallError: (error: Error) => void;
    onChat: (request: ChatRequestI | undefined) => void;
    onDownload: (content: DownloadContentType) => void;
    onEnd: (end: AppEndI) => void;
    onOpenLink: (address: string) => void;
    onRendered: () => void;
    onReport: (report: AppReportI) => void;
    onSelecting?: (isSelecting: boolean) => void;
    sendCall: (call: CallRequestI, signal: AbortSignal) => Promise<unknown>;
    title: string;
    workerCode: string;
}

export interface AppSessionI {
    locate: (target: ElementTargetType) => Promise<LocatedElementI | undefined>;
    scroll: (point: PointI, deltaX: number, deltaY: number) => void;
    sendChatAnswered: () => void;
    setSelecting: (isSelecting: boolean) => void;
    stop: () => void;
}

const BUDGETS: BudgetType[] = [
    'callData',
    'calls',
    'elements',
    'layout',
    'messages',
    'operations',
    'text',
    'textNodes',
    'time',
    'work',
];

const ERROR_PLACES: ErrorPlaceType[] = ['event', 'promise', 'render', 'script'];
const MAXIMUM_REPORT_LENGTH = 500;
const START_TIME = 15_000;

export function startAppSession({
    container,
    createFileTransfers,
    frameDocument,
    onCallError,
    onChat,
    onDownload,
    onEnd,
    onOpenLink,
    onRendered,
    onReport,
    onSelecting,
    sendCall,
    title,
    workerCode,
}: AppSessionOptionsI): AppSessionI {
    const frame = document.createElement('iframe');

    frame.setAttribute('sandbox', 'allow-scripts');
    frame.setAttribute('srcdoc', frameDocument);
    frame.setAttribute('title', title);

    let isEnded = false;
    let isRendered = false;
    let isSelecting = false;
    let isStarted = false;

    const stop = () => {
        if (isEnded) {
            return;
        }

        isEnded = true;

        frame.remove();

        window.removeEventListener('message', receive);

        clearTimeout(startTimeoutId);

        elementQuestions.cancel();
        fileTransfers.stop();
        heartbeat.stop();
        queue.stop();
    };

    const end = (appEnd: AppEndI) => {
        if (!isEnded) {
            stop();

            onEnd(appEnd);
        }
    };

    const send = (message: ViewerMessageType, transfer?: Transferable[]) => {
        if (!isEnded) {
            frameWindow?.postMessage(message, '*', transfer);
        }
    };

    const elementQuestions = createElementQuestions(send);

    const fileTransfers = createFileTransfers(send);

    const queue = createCallQueue({onOverflow: () => end({type: 'overflow'}), send: sendCall});

    const heartbeat = createHeartbeat({
        onSilence: () => end({type: 'unresponsive'}),
        sendPing: (sequence) => send({kind: 'ping', sequence, version: PROTOCOL_VERSION}),
    });

    const receiveCall = async (message: Record<string, unknown>) => {
        const {id} = message;

        if (!Number.isSafeInteger(id)) {
            return;
        }

        const result = {id: id as number, kind: 'result' as const, version: PROTOCOL_VERSION};

        const refuse = (error: Error) => {
            if (!isEnded) {
                send({...result, error: error.message});

                onCallError(error);
            }
        };

        const call = toCallRequest(message);

        if (!call) {
            refuse(new Error('The viewer does not accept this call.'));

            return;
        }

        try {
            const value = await queue.enqueue(call);

            send({...result, value});

            if (!isEnded && isFailedRun(call, value)) {
                onCallError(new CallError(getFailedRunMessage(value), 'WORKFLOW_FAILED'));
            }
        } catch (error) {
            refuse(error instanceof Error ? error : new Error('The call failed.'));
        }
    };

    const changeChat = limitChatRequests<ChatRequestI | undefined>((request) => {
        if (!isEnded) {
            onChat(request);
        }
    });

    const receiveChat = (message: Record<string, unknown>) => {
        const request = readChatRequest(message);

        if (request) {
            changeChat(request);
        }
    };

    const receiveDownload = (message: Record<string, unknown>) => {
        const {id} = message;

        if (!Number.isSafeInteger(id)) {
            return;
        }

        const result = {id: id as number, kind: 'result' as const, version: PROTOCOL_VERSION};

        const content = readDownload(message);

        if (!content) {
            send({...result, error: DOWNLOAD_TOO_LARGE_MESSAGE});

            return;
        }

        try {
            onDownload(content);

            send(result);
        } catch (error) {
            send({...result, error: error instanceof Error ? error.message : 'The file could not be prepared.'});
        }
    };

    const receiveReport = (kind: AppReportI['kind'], {line, message, where}: Record<string, unknown>) => {
        if (typeof message !== 'string') {
            return;
        }

        const shortMessage =
            message.length > MAXIMUM_REPORT_LENGTH ? `${message.slice(0, MAXIMUM_REPORT_LENGTH)}...` : message;

        if (kind === 'error' && where === 'call') {
            onCallError(new CallError(shortMessage));

            return;
        }

        const report: AppReportI = {kind, message: shortMessage};

        if (Number.isSafeInteger(line) && (line as number) > 0) {
            report.line = line as number;
        }

        const errorPlace = ERROR_PLACES.find((place) => place === where);

        if (kind === 'error' && errorPlace) {
            report.where = errorPlace;
        }

        onReport(report);
    };

    const receiveRendered = (message: Record<string, unknown>) => {
        if (!isRendered && Object.keys(message).length === 2) {
            isRendered = true;

            onRendered();
        }
    };

    const receiveSelecting = ({isOn}: Record<string, unknown>) => {
        if (isOn === isSelecting) {
            if (isSelecting) {
                frame.setAttribute('tabindex', '-1');
            }

            onSelecting?.(isSelecting);
        }
    };

    const setSelecting = (isOn: boolean) => {
        elementQuestions.cancel();

        isSelecting = isOn;

        if (!isOn) {
            frame.removeAttribute('tabindex');
        }

        send({isOn, kind: 'selecting', version: PROTOCOL_VERSION});
    };

    const receiveReady = () => {
        if (isStarted) {
            return;
        }

        isStarted = true;

        clearTimeout(startTimeoutId);

        send({code: workerCode, kind: 'start', version: PROTOCOL_VERSION});

        heartbeat.start();
    };

    const receive = ({data, source}: MessageEvent<unknown>) => {
        if (isEnded || !frameWindow || source !== frameWindow) {
            return;
        }

        if (!isRecord(data) || data.version !== PROTOCOL_VERSION) {
            return;
        }

        if (data.kind === 'ready') {
            receiveReady();
        } else if (!isStarted) {
            return;
        } else if (data.kind === 'call') {
            void receiveCall(data);
        } else if (data.kind === 'chat') {
            receiveChat(data);
        } else if (data.kind === 'chatClosed') {
            changeChat(undefined);
        } else if (data.kind === 'download') {
            receiveDownload(data);
        } else if (data.kind === 'error' || data.kind === 'renderError') {
            receiveReport(data.kind, data);
        } else if (data.kind === 'rendered') {
            receiveRendered(data);
        } else if (data.kind === 'openLink') {
            if (typeof data.address === 'string') {
                onOpenLink(data.address);
            }
        } else if (data.kind === 'pong') {
            heartbeat.receive(data.sequence);
        } else if (data.kind === 'budgetExceeded') {
            const budget = BUDGETS.find((name) => name === data.budget);

            end({...(budget && {budget}), type: 'budget'});
        } else if (data.kind === 'located') {
            elementQuestions.receive(data);
        } else if (data.kind === 'selecting') {
            receiveSelecting(data);
        } else if (isFileRequest(data)) {
            fileTransfers.receive(data);
        }
    };

    window.addEventListener('message', receive);

    container.append(frame);

    const frameWindow = frame.contentWindow;

    const startTimeoutId = setTimeout(() => end({type: 'start'}), START_TIME);

    return {
        locate: elementQuestions.ask,
        scroll: ({x, y}, deltaX, deltaY) => send({deltaX, deltaY, kind: 'scroll', version: PROTOCOL_VERSION, x, y}),
        sendChatAnswered: () => send({kind: 'chatAnswered', version: PROTOCOL_VERSION}),
        setSelecting,
        stop,
    };
}

function getFailedRunMessage({errorMessage}: Record<string, unknown>) {
    return typeof errorMessage === 'string' && errorMessage ? errorMessage : 'The workflow failed.';
}

function isFailedRun({method}: CallRequestI, value: unknown): value is Record<string, unknown> {
    return (method === 'getRun' || method === 'runWorkflow') && isRecord(value) && value.status === 'FAILED';
}
