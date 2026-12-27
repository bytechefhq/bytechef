import {waitFor, within} from '@testing-library/dom';
import {expect} from 'vitest';

import {createTestRuntime} from '../../worker/tests/testRuntime';
import {listenToEvents} from '../events';
import {createFileRequests} from '../files/fileRequests';
import {createRenderer} from '../renderer';

import type {CallMessageI, EventMessageI, FileEventDetailType} from '../../worker/protocol';
import type {FileAnswerType, FileRequestType, RendererMessageType} from '../frameProtocol';
import type {ElementNodeI} from '../nodes';

type WithoutPlaceType<AnswerType> = AnswerType extends unknown ? Omit<AnswerType, 'requestId' | 'version'> : never;

export async function startFrameRuntime(source: string, answer?: (call: CallMessageI) => unknown, hasIcon = false) {
    const fileMessages: FileRequestType[] = [];
    const openedAddresses: string[] = [];
    const refusals: RendererMessageType[] = [];

    const requests = createFileRequests((message) => fileMessages.push(message));

    const runtime = await createTestRuntime(answer, (post) => {
        const root = document.createElement('div');

        document.body.appendChild(root);

        let sendFileEvent: (elementNode: ElementNodeI, detail: FileEventDetailType) => void = () => undefined;
        let sequence = 0;

        const renderer = createRenderer(root, (message) => refusals.push(message), {
            requests,
            sendEvent: (elementNode, detail) => sendFileEvent(elementNode, detail),
        });

        const sendEvent = (message: EventMessageI) => {
            ({sequence} = message);

            post(message);
        };

        ({sendFileEvent} = listenToEvents(root, renderer, sendEvent, (address) => openedAddresses.push(address)));

        return {
            apply: renderer.apply,
            getCounts: () => ({known: 0, live: root.querySelectorAll('*').length}),
            getSequence: () => sequence,
            root,
        };
    });

    runtime.start(source, hasIcon);

    await waitFor(() => expect(runtime.root).not.toBeEmptyDOMElement());

    return {
        ...runtime,
        answerFile: (
            fileAnswer: WithoutPlaceType<FileAnswerType>,
            requestId = fileMessages.findLast(({kind}) => kind !== 'cancelFile')!.requestId
        ) => requests.receive({...fileAnswer, requestId, version: 1} as FileAnswerType),
        fileMessages,
        openedAddresses,
        refusals,
        screen: within(runtime.root),
    };
}
