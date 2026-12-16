import {type EventTargetI, PROTOCOL_VERSION, type UiMessageI} from '../worker/protocol';
import {DATE_TYPES, TAGS, toAppIdentifier} from './allowlist';
import {checkAttributes, getDefaultAttributes, isRecord, quoteName, translateAttributes} from './attributes';
import {type TallyType, createBudgets} from './budgets';
import {captureDomFunctions} from './domFunctions';
import {createFields} from './fields';
import {type ElementNodeI, type NodeType, createElementNode, isElementNode, listNodes} from './nodes';
import {createReportFilter, cutText} from './reports';
import {scrollInsideFrame} from './scrolling';

import type {RendererMessageType} from './frameProtocol';

const MAXIMUM_DEPTH = 64;
const MAXIMUM_REPORT_LENGTH = 300;
const MAXIMUM_TEXT_LENGTH = 100_000;

const CREATE_WORK = 10;
const DATE_FIELD_WORK = 200;

export function createRenderer(root: HTMLElement, post: (message: RendererMessageType) => void) {
    const dom = captureDomFunctions();

    const budgets = createBudgets((budget) => post({budget, kind: 'budgetExceeded', version: PROTOCOL_VERSION}));
    const fields = createFields(dom, (message) => report('attributes', message));
    const shouldReport = createReportFilter();

    const elementNodes = new WeakMap<Node, ElementNodeI>();
    const nodes = new Map<number, NodeType>();
    const rootNode = createElementNode(0, root, 'div');

    const handlers = new Map<string, (operation: unknown[]) => void>([
        ['append', ([, parentId, childId]) => placeNode(getParent(parentId), getNode(childId), null)],
        ['attributes', ([, nodeId, values]) => setAttributes(getElementNode(nodeId), values)],
        ['create', ([, nodeId, tag]) => createElement(nodeId, tag)],
        ['createText', ([, nodeId, text]) => createText(nodeId, text)],
        [
            'focus',
            ([, nodeId]) => {
                focusedNode = getElementNode(nodeId);
            },
        ],
        [
            'insertBefore',
            ([, parentId, childId, nextId]) => placeNode(getParent(parentId), getNode(childId), getNode(nextId)),
        ],
        ['remove', ([, nodeId]) => removeNode(getNode(nodeId))],
        [
            'scrollIntoView',
            ([, nodeId]) => {
                scrolledNode = getElementNode(nodeId);
            },
        ],
        ['setText', ([, nodeId, text]) => setText(getNode(nodeId), text)],
    ]);

    let acknowledgedSequence = 0;
    let focusedNode: ElementNodeI | undefined;
    let scrolledNode: ElementNodeI | undefined;

    function apply(message: UiMessageI) {
        if (budgets.isExceeded() || !budgets.startMessage()) {
            return;
        }

        if (!isRecord(message) || message.kind !== 'ui' || message.version !== PROTOCOL_VERSION) {
            report('ui', 'The message is not valid.');

            return;
        }

        const operations: unknown = message.operations;

        if (!Array.isArray(operations)) {
            report('ui', 'The message has no list of operations.');

            return;
        }

        if (!budgets.takeOperations(operations.length)) {
            return;
        }

        if (Number.isSafeInteger(message.acknowledgedSequence)) {
            ({acknowledgedSequence} = message);
        }

        focusedNode = undefined;
        scrolledNode = undefined;

        for (let index = 0; index < operations.length && !budgets.isExceeded(); index++) {
            applyOperation(operations[index]);
        }

        if (!budgets.isExceeded()) {
            attempt('attributes', () => fields.write(acknowledgedSequence, budgets.work));
            attempt('focus', moveFocus);
        }
    }

    function applyOperation(operation: unknown) {
        const name: unknown = Array.isArray(operation) ? operation[0] : undefined;

        const handler = typeof name === 'string' ? handlers.get(name) : undefined;

        if (handler) {
            attempt(name as string, () => handler(operation as unknown[]));
        } else {
            report('unknown', 'The operation is not valid.');
        }
    }

    function attempt(operationName: string, action: () => void) {
        try {
            action();
        } catch (error) {
            report(operationName, error instanceof Error ? error.message : String(error));
        }
    }

    function changeTextLength(node: NodeType, textLength: number) {
        if (!budgets.reserve('text', textLength - node.textLength)) {
            return false;
        }

        node.textLength = textLength;

        return true;
    }

    function checkNewId(nodeId: unknown): asserts nodeId is number {
        if (!isNodeId(nodeId) || nodes.has(nodeId)) {
            throw new Error('The id of the new node is not valid or already used.');
        }
    }

    function createElement(nodeId: unknown, tag: unknown) {
        checkNewId(nodeId);

        if (typeof tag !== 'string') {
            throw new Error('The new element has no tag.');
        }

        if (!budgets.work(CREATE_WORK) || !budgets.reserve('elements', 1)) {
            return;
        }

        if (!TAGS.has(tag)) {
            report('create', `The element ${quoteName(tag)} is not available in an app.`);
        }

        const allowedTag = TAGS.has(tag) ? tag : 'span';

        const elementNode = createElementNode(nodeId, dom.createElement(document, allowedTag), allowedTag);

        nodes.set(nodeId, elementNode);
        elementNodes.set(elementNode.node, elementNode);

        writeAttributes(elementNode, getDefaultAttributes(allowedTag));
    }

    function createText(nodeId: unknown, text: unknown) {
        checkNewId(nodeId);

        const allowedText = toAllowedText('createText', text);

        if (!budgets.work(CREATE_WORK) || !budgets.reserve('textNodes', 1)) {
            return;
        }

        if (budgets.reserve('text', allowedText.length)) {
            const node = dom.createTextNode(document, allowedText);

            nodes.set(nodeId, {node, nodeId, parent: null, textLength: allowedText.length});
        }
    }

    function findElement(target: EventTarget | null) {
        let node = target instanceof Node ? target : null;

        while (node) {
            const elementNode = elementNodes.get(node);

            if (elementNode) {
                return elementNode;
            }

            node = dom.parentNode.read(node);
        }

        return undefined;
    }

    function forgetNode(node: NodeType) {
        nodes.delete(node.nodeId);

        changeTextLength(node, 0);

        if (isElementNode(node)) {
            budgets.reserve('elements', -1);

            releaseTallies(node);

            elementNodes.delete(node.node);
            fields.forget(node);
        } else {
            budgets.reserve('textNodes', -1);
        }
    }

    function getElementNode(nodeId: unknown) {
        const node = getNode(nodeId);

        if (!isElementNode(node)) {
            throw new Error('The node is not an element.');
        }

        return node;
    }

    function getNode(nodeId: unknown) {
        const node = isNodeId(nodeId) ? nodes.get(nodeId) : undefined;

        if (!node) {
            throw new Error('The node is not known.');
        }

        return node;
    }

    function getParent(nodeId: unknown) {
        return nodeId === 0 ? rootNode : getElementNode(nodeId);
    }

    function isNodeId(value: unknown): value is number {
        return Number.isSafeInteger(value) && (value as number) > 0;
    }

    function moveFocus() {
        if ((!focusedNode && !scrolledNode) || !dom.hasFocus(document)) {
            return;
        }

        if (focusedNode && nodes.get(focusedNode.nodeId) === focusedNode) {
            dom.focus(focusedNode.node, {preventScroll: true});

            scrollInsideFrame(dom, focusedNode.node, 'nearest');
        }

        if (scrolledNode && nodes.get(scrolledNode.nodeId) === scrolledNode) {
            scrollInsideFrame(dom, scrolledNode.node, 'start');
        }
    }

    function placeNode(parent: ElementNodeI, child: NodeType, nextChild: NodeType | null) {
        if (nextChild && (nextChild.parent !== parent || nextChild === child)) {
            throw new Error('The next node is not another child of the same parent.');
        }

        let height = isElementNode(child) ? child.height : 0;
        let depth = 0;

        for (let node: ElementNodeI | null = parent; node && node !== rootNode; node = node.parent) {
            if (node === child) {
                throw new Error('A node cannot be inside itself.');
            }

            depth++;
        }

        if (depth + height > MAXIMUM_DEPTH) {
            throw new Error(`Elements can be at most ${MAXIMUM_DEPTH} deep.`);
        }

        if (child.parent && !budgets.work(listNodes(child).length)) {
            return;
        }

        dom.insertBefore(parent.node, child.node, nextChild && nextChild.node);

        child.parent?.children.delete(child);

        child.parent = parent;

        parent.children.add(child);

        for (let node: ElementNodeI | null = parent; node && node.height <= height; node = node.parent) {
            node.height = ++height;
        }
    }

    function readTarget(elementNode: ElementNodeI): EventTargetI {
        const {attributes, node, tag} = elementNode;

        return {
            ...(tag === 'input' ? {checked: dom.checked.read(node)} : {}),
            id: toAppIdentifier(attributes.get('id')),
            name: attributes.get('name') || '',
            type: getFieldType(elementNode),
            value: fields.read(elementNode),
        };
    }

    function releaseTallies(elementNode: ElementNodeI) {
        for (const [tally, amount] of elementNode.tallies) {
            budgets.release(tally, amount);
        }

        elementNode.tallies = [];
    }

    function removeNode(node: NodeType) {
        listNodes(node).forEach(forgetNode);

        if (node.parent) {
            node.parent.children.delete(node);

            dom.removeChild(node.parent.node, node.node);
        }
    }

    function report(operationName: string, message: string) {
        const shortMessage = cutText(message, MAXIMUM_REPORT_LENGTH);

        if (shouldReport(`${operationName} ${shortMessage}`)) {
            post({kind: 'renderError', message: shortMessage, op: operationName, version: PROTOCOL_VERSION});
        }
    }

    function setAttributes(elementNode: ElementNodeI, values: unknown) {
        checkAttributes(values);

        releaseTallies(elementNode);

        const {attributes, declarations} = translateAttributes(elementNode.tag, values, {
            refuse: (message) => report('attributes', message),
            takeTally: (tally: TallyType, amount: number) => {
                const isTaken = budgets.take(tally, amount);

                if (isTaken) {
                    elementNode.tallies.push([tally, amount]);
                }

                return isTaken;
            },
        });

        const wantedValues = fields.toWantedValues(elementNode, values);

        const textLength = [
            ...attributes.values(),
            ...declarations.flat(),
            ...[wantedValues.defaultValue ?? [], wantedValues.value ?? []].flat(),
        ].reduce((sum, text) => sum + text.length, 0);

        const isDateField = elementNode.tag === 'input' && DATE_TYPES.includes(attributes.get('type') || '');

        const work = attributes.size + declarations.length + (isDateField ? DATE_FIELD_WORK : 1);

        if (!budgets.work(work) || !changeTextLength(elementNode, textLength)) {
            return;
        }

        writeAttributes(elementNode, attributes);
        writeStyle(elementNode, declarations);

        fields.update(elementNode, wantedValues);

        elementNode.hasValues = true;
    }

    function setText(node: NodeType, text: unknown) {
        if (isElementNode(node)) {
            throw new Error('The node is not a text.');
        }

        const allowedText = toAllowedText('setText', text);

        if (budgets.work(1) && changeTextLength(node, allowedText.length)) {
            dom.textData.write(node.node, allowedText);
        }
    }

    function toAllowedText(operationName: string, text: unknown) {
        if (typeof text !== 'string') {
            throw new Error('The text is not valid.');
        }

        if (text.length > MAXIMUM_TEXT_LENGTH) {
            report(operationName, `A text was cut after ${MAXIMUM_TEXT_LENGTH} characters.`);
        }

        return text.slice(0, MAXIMUM_TEXT_LENGTH);
    }

    function writeAttributes(elementNode: ElementNodeI, attributes: ReadonlyMap<string, string>) {
        const {attributes: previousAttributes, node} = elementNode;

        elementNode.attributes = attributes;

        for (const name of previousAttributes.keys()) {
            if (!attributes.has(name)) {
                dom.removeAttribute(node, name);
            }
        }

        for (const [name, text] of attributes) {
            if (previousAttributes.get(name) !== text) {
                dom.setAttribute(node, name, text);
            }
        }
    }

    function writeStyle(elementNode: ElementNodeI, declarations: [property: string, text: string][]) {
        const style = declarations.map((declaration) => declaration.join(':')).join(';');

        if (style === elementNode.style) {
            return;
        }

        elementNode.style = style;

        dom.removeAttribute(elementNode.node, 'style');

        const styleDeclaration = dom.style.read(elementNode.node);

        for (const [property, text] of declarations) {
            dom.setProperty(styleDeclaration, property, text);
        }
    }

    return {apply, findElement, readTarget};
}

export type RendererType = ReturnType<typeof createRenderer>;

function getFieldType({attributes, tag}: ElementNodeI) {
    switch (tag) {
        case 'button':
            return attributes.get('type') || 'submit';
        case 'input':
            return attributes.get('type') || 'text';
        case 'select':
            return attributes.has('multiple') ? 'select-multiple' : 'select-one';
        default:
            return tag === 'textarea' ? tag : '';
    }
}
