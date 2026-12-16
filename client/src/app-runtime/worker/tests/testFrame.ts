import {EVENT_TYPES, type EventMessageI, PROTOCOL_VERSION, type StyleType, type UiMessageI} from '../protocol';

interface ControlledElementI extends HTMLInputElement {
    lastSequence?: number;
    wantedChecked?: boolean;
    wantedValue?: string;
}

const PROPERTY_NAMES: Record<string, string> = {className: 'class', colSpan: 'colspan', htmlFor: 'for'};

export interface TestFrameI {
    apply: (message: UiMessageI) => void;
    getCounts: () => {known: number; live: number};
    getSequence: () => number;
    root: HTMLElement;
}

export function createTestFrame(post: (message: EventMessageI) => void): TestFrameI {
    const root = document.createElement('div');

    document.body.appendChild(root);

    const nodes = new Map<number, Node>([[0, root]]);
    const nodeIds = new WeakMap<Node, number>();
    const controlledElements = new Set<ControlledElementI>();

    let sequence = 0;

    const postEvent = (
        type: EventMessageI['type'],
        element: ControlledElementI,
        extra: Partial<EventMessageI> = {}
    ) => {
        let node: Node | null = element;

        while (node && !nodeIds.has(node)) {
            node = node.parentNode;
        }

        if (!node) {
            return;
        }

        element.lastSequence = ++sequence;

        post({
            kind: 'event',
            nodeId: nodeIds.get(node)!,
            sequence,
            target: {
                checked: element.checked,
                id: element.id,
                name: element.name,
                type: element.type,
                value: element.value,
            },
            type,
            version: PROTOCOL_VERSION,
            ...extra,
        });
    };

    const submit = (form: HTMLFormElement) => {
        if (form.checkValidity()) {
            postEvent('submit', form as unknown as ControlledElementI);
        }
    };

    for (const type of EVENT_TYPES) {
        root.addEventListener(type, (event) => {
            const element = event.target as ControlledElementI;

            const isChoice = element.type === 'checkbox' || element.type === 'radio' || element.localName === 'select';

            if (type === 'submit') {
                event.preventDefault();
            } else if (type === 'input') {
                if (!isChoice) {
                    postEvent(type, element);
                }
            } else if (type === 'change') {
                if (isChoice) {
                    postEvent(type, element);
                }
            } else if (type === 'keydown') {
                const {ctrlKey, key, metaKey, shiftKey} = event as KeyboardEvent;

                postEvent(type, element, {ctrlKey, key, metaKey, shiftKey});

                if (key === 'Enter' && element.form) {
                    event.preventDefault();

                    submit(element.form);
                }
            } else {
                postEvent(type, element);

                if (type === 'click' && element.localName === 'button' && element.type === 'submit' && element.form) {
                    event.preventDefault();

                    submit(element.form);
                }
            }
        });
    }

    const setAttributes = (element: ControlledElementI, attributes: Record<string, unknown>) => {
        for (const name of element.getAttributeNames()) {
            element.removeAttribute(name);
        }

        for (const [name, value] of Object.entries(attributes)) {
            if (name === 'value' && element.localName !== 'option') {
                element.wantedValue = String(value ?? '');

                controlledElements.add(element);
            } else if (name === 'checked') {
                element.wantedChecked = Boolean(value);

                controlledElements.add(element);
            } else if (name === 'style') {
                for (const [styleName, styleValue] of Object.entries(value as StyleType)) {
                    Object.assign(element.style, {
                        [styleName]: typeof styleValue === 'number' ? `${styleValue}px` : styleValue,
                    });
                }
            } else if (typeof value === 'boolean' && !name.startsWith('aria-')) {
                element.toggleAttribute(name, value);
            } else {
                element.setAttribute(PROPERTY_NAMES[name] || name, String(value));
            }
        }
    };

    const apply = ({acknowledgedSequence, operations}: UiMessageI) => {
        for (const operation of operations) {
            const node = nodes.get(operation[1])!;

            switch (operation[0]) {
                case 'append':
                    node.appendChild(nodes.get(operation[2])!);

                    break;
                case 'attributes':
                    setAttributes(node as ControlledElementI, operation[2]);

                    break;
                case 'create': {
                    const element = document.createElement(operation[2]);

                    nodes.set(operation[1], element);
                    nodeIds.set(element, operation[1]);

                    break;
                }
                case 'createText':
                    nodes.set(operation[1], document.createTextNode(operation[2]));

                    break;
                case 'focus':
                    (node as HTMLElement).focus();

                    break;
                case 'insertBefore':
                    node.insertBefore(nodes.get(operation[2])!, nodes.get(operation[3])!);

                    break;
                case 'remove':
                    node.parentNode!.removeChild(node);

                    for (const [nodeId, knownNode] of nodes) {
                        if (node.contains(knownNode)) {
                            nodes.delete(nodeId);
                        }
                    }

                    break;
                case 'setText':
                    node.textContent = operation[2];
            }
        }

        for (const element of controlledElements) {
            if (!element.isConnected) {
                controlledElements.delete(element);
            } else if ((element.lastSequence || 0) <= acknowledgedSequence) {
                if (element.wantedValue !== undefined && element.value !== element.wantedValue) {
                    element.value = element.wantedValue;
                }

                if (element.wantedChecked !== undefined) {
                    element.checked = element.wantedChecked;
                }
            }
        }
    };

    const countNodes = (node: Node): number =>
        [...node.childNodes].reduce((count, child) => count + countNodes(child), 1);

    return {
        apply,
        getCounts: () => ({known: nodes.size, live: countNodes(root)}),
        getSequence: () => sequence,
        root,
    };
}
