import {type AttributesType, type OperationType, PROTOCOL_VERSION, type UiMessageI} from '../../worker/protocol';
import {createRenderer} from '../renderer';

import type {RendererMessageType} from '../frameProtocol';

export function createTestRenderer() {
    const root = document.createElement('div');

    document.body.appendChild(root);

    const messages: RendererMessageType[] = [];

    const renderer = createRenderer(root, (message) => messages.push(message));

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
        getBudgets: () => messages.flatMap((message) => (message.kind === 'budgetExceeded' ? [message.budget] : [])),
        getErrors: () => messages.filter((message) => message.kind === 'renderError'),
        messages,
        renderer,
        root,
    };
}
