import {type EventMessageI, type EventTypeType, PROTOCOL_VERSION} from '../worker/protocol';
import {CHOICE_TYPES, FIELD_TAGS} from './allowlist';
import {captureDomFunctions} from './domFunctions';
import {type ElementNodeI, findPart} from './nodes';
import {isPersonEvent} from './personEvents';

import type {RendererType} from './renderer';

type KeyFieldsType = Pick<EventMessageI, 'ctrlKey' | 'key' | 'metaKey' | 'shiftKey'>;

const CONTROL_TAGS = [...FIELD_TAGS, 'button', 'label'];
const MAXIMUM_KEY_LENGTH = 32;

export function listenToEvents(
    root: HTMLElement,
    renderer: RendererType,
    send: (message: EventMessageI) => void,
    openLink: (address: string) => void
) {
    const dom = captureDomFunctions();

    let sequence = 0;

    listen('change', (elementNode) => {
        if (isChoice(elementNode)) {
            sendEvent('change', elementNode);
        }
    });

    listen('click', (elementNode, event) => {
        sendEvent('click', elementNode);

        followLink(elementNode, event);

        const button = findPart(elementNode, 'button');

        if (button && isSubmitButton(button)) {
            event.preventDefault();

            submit(button);
        }
    });

    listen('input', (elementNode) => {
        if (!isChoice(elementNode)) {
            sendEvent('input', elementNode);
        }
    });

    listen('keydown', (elementNode, event) => {
        const {ctrlKey, isComposing, key, metaKey, repeat, shiftKey} = event as KeyboardEvent;

        sendEvent('keydown', elementNode, {ctrlKey, key: key.slice(0, MAXIMUM_KEY_LENGTH), metaKey, shiftKey});

        if (key === 'Enter' && !isComposing && elementNode.tag === 'input') {
            event.preventDefault();

            submit(elementNode);
        } else if (key === 'Enter' && !isComposing && !repeat && elementNode.tag === 'a') {
            followLink(elementNode, event);
        }
    });

    for (const type of ['dblclick', 'focusin', 'focusout'] as const) {
        listen(type, (elementNode) => sendEvent(type, elementNode));
    }

    dom.addEventListener(root, 'beforeinput', (event) => {
        const elementNode = event.cancelable && renderer.findElement(event.target);

        if (elementNode && !renderer.takesInsertion(elementNode, event as InputEvent)) {
            event.preventDefault();
        }
    });

    dom.addEventListener(root, 'submit', (event) => event.preventDefault(), {capture: true});

    function findLink(elementNode: ElementNodeI) {
        for (
            let node: ElementNodeI | null = elementNode;
            node && !CONTROL_TAGS.includes(node.tag);
            node = node.parent
        ) {
            if (node.tag === 'a') {
                return node;
            }
        }

        return undefined;
    }

    function followLink(elementNode: ElementNodeI, event: Event) {
        const link = findLink(elementNode);

        if (
            link?.linkAddress &&
            isPersonEvent(event) &&
            !renderer.wasFocusedByApp(elementNode, event.timeStamp) &&
            !renderer.wasFocusedByApp(link, event.timeStamp)
        ) {
            openLink(link.linkAddress);
        }
    }

    function isChoice({attributes, tag}: ElementNodeI) {
        return tag === 'select' || (tag === 'input' && CHOICE_TYPES.includes(attributes.get('type') || ''));
    }

    function isSubmitButton({attributes}: ElementNodeI) {
        return attributes.get('type') !== 'button';
    }

    function listen(type: EventTypeType, handle: (elementNode: ElementNodeI, event: Event) => void) {
        dom.addEventListener(root, type, (event) => {
            const elementNode = renderer.findElement(event.target);

            if (elementNode) {
                handle(elementNode, event);
            }
        });
    }

    function sendEvent(type: EventTypeType, elementNode: ElementNodeI, keyFields: KeyFieldsType = {}) {
        renderer.markEvent(elementNode, ++sequence);

        send({
            ...keyFields,
            kind: 'event',
            nodeId: elementNode.nodeId,
            sequence,
            target: renderer.readTarget(elementNode),
            type,
            version: PROTOCOL_VERSION,
        });
    }

    function submit(elementNode: ElementNodeI) {
        const form = findPart(elementNode, 'form');

        if (!form) {
            return;
        }

        const button = [elementNode, ...[...dom.querySelectorAll(form.node, 'button')].map(renderer.findElement)].find(
            (candidate) => candidate?.tag === 'button' && isSubmitButton(candidate)
        );

        if ((!button || !dom.matches(button.node, ':disabled')) && dom.reportValidity(form.node)) {
            sendEvent('submit', form);
        }
    }
}
