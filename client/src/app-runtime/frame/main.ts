import {limitChatRequests} from '../shared/chatLimit';
import {type ChatRequestI, readChatRequest} from '../shared/chatRequest';
import {DOWNLOAD_TOO_LARGE_MESSAGE, readDownload} from '../shared/download';
import {
    type CallMessageI,
    type ErrorMessageI,
    type ErrorPlaceType,
    PROTOCOL_VERSION,
    type ResultMessageI,
    type UiMessageI,
    isChatAnsweredMessage,
    isResultMessage,
} from '../worker/protocol';
import {isRecord} from './attributes';
import {MAXIMUMS, createRateLimit} from './budgets';
import {createCallCheck} from './callData';
import {captureDomFunctions} from './domFunctions';
import {listenToEvents} from './events';
import {createFileRequests} from './files/fileRequests';
import {
    type FileRequestType,
    type FrameMessageType,
    type RendererMessageType,
    isFileAnswerMessage,
    isLocateElementMessage,
    isMessage,
    isPingMessage,
    isScrollMessage,
    isSelectingMessage,
    isStartMessage,
} from './frameProtocol';
import {createRenderer} from './renderer';
import {createReportFilter, cutText} from './reports';
import {createSelecting} from './selecting';

const DOWNLOAD_WINDOW_LENGTH = 10_000;
const ERROR_PLACES: ErrorPlaceType[] = ['event', 'promise', 'render', 'script'];
const MAXIMUM_DOWNLOADS = 5;
const MAXIMUM_ERROR_LENGTH = 2000;
const MAXIMUM_ERRORS = 20;
const MAXIMUM_MESSAGES = 400;
const REFUSED_CALL_MESSAGE =
    'A call may hold only plain data, no object or list more than once, and at most 100,000 values ' +
    'and 5,000,000 characters.';
const TOO_MANY_DOWNLOADS_MESSAGE = 'The app prepares too many files at once. Wait a moment.';

const viewer = window.parent;

const root = document.createElement('div');

const fileRequests = createFileRequests(postFileRequest);

const renderer = createRenderer(root, postFromRenderer, {
    requests: fileRequests,
    sendEvent: (elementNode, detail) => sendFileEvent(elementNode, detail),
});

const selecting = createSelecting(
    captureDomFunctions(),
    root,
    renderer,
    (requestId, nodeId) => worker?.postMessage({kind: 'locate', nodeId, requestId, version: PROTOCOL_VERSION}),
    post
);

const checkCall = createCallCheck();
const postChat = limitChatRequests<ChatRequestI | undefined>(sendChat);
const shouldReport = createReportFilter(MAXIMUM_ERRORS);
const takeCall = createRateLimit(MAXIMUMS.calls);
const takeDownload = createRateLimit(MAXIMUM_DOWNLOADS, DOWNLOAD_WINDOW_LENGTH);
const takeMessage = createRateLimit(MAXIMUM_MESSAGES);

let hasRefusedCall = false;
let isEnded = false;
let isRendered = false;
let worker: Worker | undefined;

document.body.appendChild(root);

const {sendFileEvent} = listenToEvents(
    root,
    renderer,
    (message) => worker?.postMessage(message),
    openLink,
    selecting.isOn
);

window.addEventListener('message', ({data, source}) => {
    if (source !== viewer || isEnded) {
        return;
    }

    if (isPingMessage(data)) {
        post({kind: 'pong', sequence: data.sequence, version: PROTOCOL_VERSION});
    } else if (isStartMessage(data) && !worker) {
        startWorker(data.code);
    } else if (isResultMessage(data)) {
        worker?.postMessage(data);
    } else if (isChatAnsweredMessage(data)) {
        worker?.postMessage({kind: 'chatAnswered', version: PROTOCOL_VERSION});
    } else if (isFileAnswerMessage(data)) {
        fileRequests.receive(data);
    } else if (isSelectingMessage(data)) {
        selecting.change(data.isOn);

        post({isOn: data.isOn, kind: 'selecting', version: PROTOCOL_VERSION});
    } else if (isLocateElementMessage(data)) {
        selecting.locate(data);
    } else if (isScrollMessage(data)) {
        selecting.scroll(data);
    }
});

post({kind: 'ready', version: PROTOCOL_VERSION});

function openLink(address: string) {
    if (!isEnded) {
        post({address, kind: 'openLink', version: PROTOCOL_VERSION});
    }
}

function post(message: FrameMessageType) {
    viewer.postMessage(message, '*');
}

function postError(message: unknown, where: unknown, line?: unknown) {
    const errorMessage: ErrorMessageI = {
        kind: 'error',
        message: cutText(typeof message === 'string' ? message : 'Unknown error', MAXIMUM_ERROR_LENGTH),
        version: PROTOCOL_VERSION,
        where: ERROR_PLACES.find((place) => place === where) || 'script',
    };

    if (Number.isSafeInteger(line)) {
        errorMessage.line = line as number;
    }

    if (shouldReport(JSON.stringify(errorMessage))) {
        post(errorMessage);
    }
}

function postFileRequest(message: FileRequestType) {
    if (!isEnded) {
        post(message);
    }
}

function postFromRenderer(message: RendererMessageType) {
    post(message);

    if (message.kind === 'budgetExceeded') {
        isEnded = true;

        renderer.end();

        worker?.terminate();

        worker = undefined;
    }
}

function receiveCall(message: CallMessageI) {
    if (!takeCall()) {
        postFromRenderer({budget: 'calls', kind: 'budgetExceeded', version: PROTOCOL_VERSION});

        return;
    }

    const result = checkCall(message);

    if (result === 'plain') {
        post(message);
    } else if (result === 'exceeded') {
        postFromRenderer({budget: 'callData', kind: 'budgetExceeded', version: PROTOCOL_VERSION});
    } else {
        refuse(message.id, REFUSED_CALL_MESSAGE);

        if (!hasRefusedCall) {
            hasRefusedCall = true;

            post({kind: 'error', message: REFUSED_CALL_MESSAGE, version: PROTOCOL_VERSION, where: 'call'});
        }
    }
}

function receiveChat(message: Record<string, unknown>) {
    if (message.kind === 'chatClosed') {
        postChat(undefined);

        return;
    }

    const request = readChatRequest(message);

    if (request) {
        postChat(request);
    }
}

function sendChat(request: ChatRequestI | undefined) {
    if (!isEnded) {
        post(
            request
                ? {...request, kind: 'chat', version: PROTOCOL_VERSION}
                : {kind: 'chatClosed', version: PROTOCOL_VERSION}
        );
    }
}

function receiveDownload(message: Record<string, unknown>, id: number) {
    if (!takeDownload()) {
        refuse(id, TOO_MANY_DOWNLOADS_MESSAGE);

        return;
    }

    const content = readDownload(message);

    if (content) {
        post({...content, id, kind: 'download', version: PROTOCOL_VERSION});
    } else {
        refuse(id, DOWNLOAD_TOO_LARGE_MESSAGE);
    }
}

function receiveFromWorker(event: MessageEvent) {
    if (isEnded) {
        return;
    }

    if (selecting.isAsking() && isMessage(event.data, 'located') && selecting.receive(event.data)) {
        return;
    }

    if (!takeMessage()) {
        postFromRenderer({budget: 'messages', kind: 'budgetExceeded', version: PROTOCOL_VERSION});

        return;
    }

    const message: unknown = event.data;

    if (!isRecord(message) || message.version !== PROTOCOL_VERSION) {
        return;
    }

    if (message.kind === 'ui') {
        if (renderer.apply(message as unknown as UiMessageI) && !isRendered) {
            isRendered = true;

            post({kind: 'rendered', version: PROTOCOL_VERSION});
        }
    } else if (message.kind === 'call' && Number.isSafeInteger(message.id)) {
        receiveCall(message as unknown as CallMessageI);
    } else if (message.kind === 'download' && Number.isSafeInteger(message.id)) {
        receiveDownload(message, message.id as number);
    } else if (message.kind === 'chat' || message.kind === 'chatClosed') {
        receiveChat(message);
    } else if (message.kind === 'error' && typeof message.message === 'string') {
        postError(message.message, message.where, message.line);
    }
}

function refuse(id: number, error: string) {
    const result: ResultMessageI = {error, id, kind: 'result', version: PROTOCOL_VERSION};

    worker?.postMessage(result);
}

function startWorker(code: string) {
    try {
        worker = new Worker(URL.createObjectURL(new Blob([code], {type: 'text/javascript'})));
    } catch (error) {
        postError(error instanceof Error ? error.message : undefined, 'script');

        return;
    }

    worker.onerror = (event) => {
        event.preventDefault();

        if (!isEnded) {
            postError(event.message || 'The app could not start.', 'script');
        }
    };

    worker.onmessage = receiveFromWorker;
}
