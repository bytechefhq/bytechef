import {PROTOCOL_VERSION} from '../../worker/protocol';

import type {
    ChooseFileMessageI,
    FileAnswerType,
    FileRequestType,
    LoadPictureMessageI,
    SaveFileMessageI,
} from '../frameProtocol';

type WithoutRequestType<MessageType> = MessageType extends unknown ? Omit<MessageType, 'requestId' | 'version'> : never;

export type NewFileRequestType = WithoutRequestType<ChooseFileMessageI | LoadPictureMessageI | SaveFileMessageI>;

export interface FileRequestI {
    cancel: () => void;
}

export interface FileRequestsI {
    receive: (answer: FileAnswerType) => void;
    start: (request: NewFileRequestType, receiveAnswer: (answer: FileAnswerType) => void) => FileRequestI;
}

export function createFileRequests(post: (message: FileRequestType) => void): FileRequestsI {
    const receivers = new Map<number, (answer: FileAnswerType) => void>();

    let nextRequestId = 0;

    return {
        receive: (answer) => {
            const receiveAnswer = receivers.get(answer.requestId);

            if (answer.kind !== 'fileProgress') {
                receivers.delete(answer.requestId);
            }

            receiveAnswer?.(answer);
        },
        start: (request, receiveAnswer) => {
            const requestId = nextRequestId++;

            receivers.set(requestId, receiveAnswer);

            post({...request, requestId, version: PROTOCOL_VERSION});

            return {
                cancel: () => {
                    if (receivers.delete(requestId)) {
                        post({kind: 'cancelFile', requestId, version: PROTOCOL_VERSION});
                    }
                },
            };
        },
    };
}
