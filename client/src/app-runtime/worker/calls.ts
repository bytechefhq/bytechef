import {type CallMessageI, type CallRequestI, PROTOCOL_VERSION, type ResultMessageI} from './protocol';

interface PendingCallI {
    reject: (error: Error) => void;
    resolve: (value: unknown) => void;
}

const pendingCalls = new Map<number, PendingCallI>();

let lastCallId = 0;

export function callServer(request: CallRequestI): Promise<unknown> {
    return new Promise((resolve, reject) => {
        const id = ++lastCallId;

        const message: CallMessageI = {...request, id, kind: 'call', version: PROTOCOL_VERSION};

        self.postMessage(message);

        pendingCalls.set(id, {reject, resolve});
    });
}

export function settleCall({error, id, value}: ResultMessageI) {
    const pendingCall = pendingCalls.get(id);

    if (!pendingCall) {
        return;
    }

    pendingCalls.delete(id);

    if (error === undefined) {
        pendingCall.resolve(value);
    } else {
        pendingCall.reject(new Error(error));
    }
}
