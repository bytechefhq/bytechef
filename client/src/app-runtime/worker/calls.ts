import {
    type CallMessageI,
    type CallRequestI,
    type DownloadMessageType,
    PROTOCOL_VERSION,
    type ResultMessageI,
} from './protocol';

import type {DownloadContentType} from '../shared/download';

type RequestType = (CallRequestI & {kind: 'call'}) | (DownloadContentType & {kind: 'download'});

interface PendingRequestI {
    reject: (error: Error) => void;
    resolve: (value: unknown) => void;
}

const pendingRequests = new Map<number, PendingRequestI>();

let lastRequestId = 0;

export function callServer(request: CallRequestI): Promise<unknown> {
    return sendRequest({...request, kind: 'call'});
}

export function sendRequest(request: RequestType): Promise<unknown> {
    return new Promise((resolve, reject) => {
        const id = ++lastRequestId;

        const message: CallMessageI | DownloadMessageType = {...request, id, version: PROTOCOL_VERSION};

        self.postMessage(message);

        pendingRequests.set(id, {reject, resolve});
    });
}

export function settleRequest({error, id, value}: ResultMessageI) {
    const pendingRequest = pendingRequests.get(id);

    if (!pendingRequest) {
        return;
    }

    pendingRequests.delete(id);

    if (error === undefined) {
        pendingRequest.resolve(value);
    } else {
        pendingRequest.reject(new Error(error));
    }
}
