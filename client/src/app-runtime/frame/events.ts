import {type EventMessageI, type EventTypeType, type FileEventDetailType, PROTOCOL_VERSION} from '../worker/protocol';
import {CHOICE_TYPES, FIELD_TAGS, FILE_FIELD_TAG} from './allowlist';
import {captureDomFunctions} from './domFunctions';
import {type ElementNodeI, findPart} from './nodes';
import {isPersonEvent} from './personEvents';
import {scrollInsideFrame} from './scrolling';

import type {RendererType} from './renderer';

type ExtraFieldsType = Pick<EventMessageI, 'ctrlKey' | 'detail' | 'key' | 'metaKey' | 'shiftKey'>;

const CONTROL_TAGS = [...FIELD_TAGS, FILE_FIELD_TAG, 'button', 'label', 'summary'];
const MAXIMUM_KEY_LENGTH = 32;
const PRESSING_KEYS = ['Enter', ' '];
const UNREACHABLE_FILE_FIELD_MESSAGE = 'The form waits for the file of a file field that is hidden or disabled.';

export function listenToEvents(
    root: HTMLElement,
    renderer: RendererType,
    send: (message: EventMessageI) => void,
    openLink: (address: string) => void,
    isPaused = () => false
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
        guardFileControl(elementNode, event);

        const button = findPart(elementNode, 'button');

        if (button?.savedFile && canOpen(button, event) && !dom.matches(button.node, ':disabled')) {
            renderer.saveFile(button);
        }

        if (button && isSubmitButton(button)) {
            event.preventDefault();

            submit(button);
        }
    });

    listen('input', (elementNode) => {
        if (!isChoice(elementNode) && elementNode.tag !== FILE_FIELD_TAG) {
            sendEvent('input', elementNode);
        }
    });

    listen('keydown', (elementNode, event) => {
        const {ctrlKey, isComposing, key, metaKey, repeat, shiftKey} = event as KeyboardEvent;

        sendEvent('keydown', elementNode, {ctrlKey, key: key.slice(0, MAXIMUM_KEY_LENGTH), metaKey, shiftKey});

        if (key === 'Enter' && !isComposing && elementNode.tag === 'input') {
            event.preventDefault();

            if (!repeat && !elementNode.attributes.has('form')) {
                submit(elementNode);
            }
        } else if (key === 'Enter' && !isComposing && !repeat && elementNode.tag === 'a') {
            followLink(elementNode, event);
        } else if (PRESSING_KEYS.includes(key)) {
            guardFileControl(elementNode, event, repeat);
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

    for (const type of ['dragover', 'drop']) {
        dom.addEventListener(document, type, refuseFiles, {capture: true});
    }

    dom.addEventListener(root, 'paste', (event) => {
        if (renderer.findElement(event.target)?.tag === FILE_FIELD_TAG) {
            event.preventDefault();
        }
    });

    dom.addEventListener(root, 'submit', (event) => event.preventDefault(), {capture: true});

    return {
        sendFileEvent: (elementNode: ElementNodeI, detail: FileEventDetailType) =>
            sendEvent('file', elementNode, {detail}),
    };

    function canOpen(elementNode: ElementNodeI, event: Event) {
        return isPersonEvent(event) && !renderer.wasFocusedByApp(elementNode, event.timeStamp);
    }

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

        if (link?.linkAddress && canOpen(link, event)) {
            openLink(link.linkAddress);
        }
    }

    function guardFileControl(elementNode: ElementNodeI, event: Event, isHeld = false) {
        const isGuarded = isHeld || renderer.wasFocusedByApp(elementNode, event.timeStamp);

        if (elementNode.tag === FILE_FIELD_TAG ? isGuarded : elementNode.savedFile && isHeld) {
            event.preventDefault();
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
            if (isPaused()) {
                event.preventDefault();

                return;
            }

            const elementNode = renderer.findElement(event.target);

            if (elementNode) {
                handle(elementNode, event);
            }
        });
    }

    function findPendingFileField(form: ElementNodeI) {
        return [...dom.querySelectorAll(form.node, 'input[type=file]')]
            .map(renderer.findElement)
            .find((elementNode) => elementNode?.fileField?.isPending());
    }

    function sendEvent(type: EventTypeType, elementNode: ElementNodeI, extraFields: ExtraFieldsType = {}) {
        renderer.markEvent(elementNode, ++sequence);

        send({
            ...extraFields,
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

        if (button && dom.matches(button.node, ':disabled')) {
            return;
        }

        const pendingFileField = findPendingFileField(form);

        if (pendingFileField) {
            if (!pendingFileField.fileField!.focus()) {
                renderer.report('submit', UNREACHABLE_FILE_FIELD_MESSAGE);
            }

            pendingFileField.focusedAt = performance.now();

            scrollInsideFrame(dom, pendingFileField.node, 'nearest');
        } else if (dom.reportValidity(form.node)) {
            sendEvent('submit', form);
        }
    }
}

function refuseFiles(event: Event) {
    const {dataTransfer} = event as DragEvent;

    if (dataTransfer?.types.includes('Files')) {
        event.preventDefault();

        dataTransfer.dropEffect = 'none';
    }
}
