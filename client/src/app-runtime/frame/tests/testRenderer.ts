import {type AttributesType, type OperationType, PROTOCOL_VERSION, type UiMessageI} from '../../worker/protocol';
import {createFileRequests} from '../files/fileRequests';
import {createRenderer} from '../renderer';

import type {FileEventDetailType} from '../../worker/protocol';
import type {FileRequestType, RendererMessageType} from '../frameProtocol';
import type {ElementNodeI} from '../nodes';

export function createTestRenderer() {
    const root = document.createElement('div');

    document.body.appendChild(root);

    const fileEvents: [nodeId: number, detail: FileEventDetailType][] = [];
    const fileMessages: FileRequestType[] = [];
    const messages: RendererMessageType[] = [];

    const fileRequests = createFileRequests((message) => fileMessages.push(message));

    const files = {
        requests: fileRequests,
        sendEvent: ({nodeId}: ElementNodeI, detail: FileEventDetailType) => {
            fileEvents.push([nodeId, detail]);
        },
    };

    const renderer = createRenderer(root, (message) => messages.push(message), files);

    const draw = (operations: unknown, acknowledgedSequence: unknown = 0) =>
        renderer.apply(
            structuredClone({
                acknowledgedSequence,
                kind: 'ui',
                operations,
                version: PROTOCOL_VERSION,
            }) as UiMessageI
        );

    return {
        draw,
        drawElement: (tag: string, attributes: Record<string, unknown> = {}, nodeId = 1) => {
            draw([
                ['create', nodeId, tag],
                ['attributes', nodeId, attributes as AttributesType],
                ['append', 0, nodeId],
            ] satisfies OperationType[]);

            return root.lastElementChild as HTMLElement;
        },
        fileEvents,
        fileMessages,
        fileRequests,
        files,
        getBudgets: () => messages.flatMap((message) => (message.kind === 'budgetExceeded' ? [message.budget] : [])),
        getErrors: () => messages.filter((message) => message.kind === 'renderError'),
        messages,
        renderer,
        root,
    };
}
