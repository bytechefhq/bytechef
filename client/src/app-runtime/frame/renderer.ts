import {type EventTargetI, PROTOCOL_VERSION, type UiMessageI} from '../worker/protocol';
import {DATE_TYPES, FONT_CLASSES, TAGS, toAppIdentifier} from './allowlist';
import {createAttributeCheck, getDefaultAttributes, isRecord, quoteName, translateAttributes} from './attributes';
import {type TallyType, createBudgets} from './budgets';
import {captureDomFunctions} from './domFunctions';
import {createFields} from './fields';
import {getLayoutCost, getLayoutFactor} from './layoutCost';
import {
    type ElementNodeI,
    type NodeType,
    createElementNode,
    findPart,
    getHeight,
    isElementNode,
    listNodes,
    measureText,
    replaceChildHeight,
} from './nodes';
import {createReportFilter, cutText} from './reports';
import {scrollInsideFrame} from './scrolling';
import {createTextDisplay} from './textDisplay';

import type {RendererMessageType} from './frameProtocol';

const MAXIMUM_DEPTH = 64;
const MAXIMUM_OPTION_LENGTH = 10_000;
const MAXIMUM_REPORT_LENGTH = 300;
const MAXIMUM_TEXT_LENGTH = 100_000;

const CHARACTERS_PER_WORK = 10;
const CREATE_WORK = 10;
const DATE_FIELD_WORK = 200;

export function createRenderer(root: HTMLElement, post: (message: RendererMessageType) => void) {
    const dom = captureDomFunctions();

    const budgets = createBudgets((budget) => post({budget, kind: 'budgetExceeded', version: PROTOCOL_VERSION}));
    const fields = createFields(dom, (message) => report('attributes', message), budgets.work);
    const shouldReport = createReportFilter();

    const elementNodes = new WeakMap<Node, ElementNodeI>();
    const nodes = new Map<number, NodeType>();
    const rootNode = createElementNode(0, root, 'div');

    const textDisplay = createTextDisplay(dom, budgets, rootNode, (message) => report('text', message));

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
    let checkAttributes = createAttributeCheck(budgets.work);
    let checkedAt = 0;
    let focusedNode: ElementNodeI | undefined;
    let scrolledNode: ElementNodeI | undefined;

    function apply(message: UiMessageI) {
        if (budgets.isExceeded() || !budgets.startMessage()) {
            return;
        }

        checkedAt = performance.now();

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

        checkAttributes = createAttributeCheck(budgets.work);
        focusedNode = undefined;
        scrolledNode = undefined;

        for (let index = 0; index < operations.length && !budgets.isExceeded(); index++) {
            applyOperation(operations[index]);
            takeTime();
        }

        if (!budgets.isExceeded()) {
            attempt('text', () => textDisplay.show(nodes));
            attempt('attributes', () => fields.write(acknowledgedSequence));
            attempt('focus', moveFocus);

            dom.getBoundingClientRect(root);

            takeTime();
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

    function changeFontStyle(elementNode: ElementNodeI, declarations: [property: string, text: string][]) {
        const {attributes, fontStyle} = elementNode;

        const classNames = (attributes.get('class') || '').split(' ').filter((name) => FONT_CLASSES.has(name));
        const fontDeclarations = declarations.filter(([property]) => property.startsWith('font-'));

        elementNode.fontStyle = [...classNames, attributes.get('lang') || '', ...fontDeclarations.flat()]
            .filter(Boolean)
            .join(' ');

        if (elementNode.fontStyle === fontStyle) {
            textDisplay.add(elementNode);
        } else {
            const childNodes = listNodes(elementNode);

            if (budgets.work(childNodes.length)) {
                childNodes.forEach(textDisplay.add);
            }
        }
    }

    function changeLayoutCost(parent: ElementNodeI | null, amount: number) {
        let change = amount;

        for (let node = parent; node && change !== 0; node = node.parent) {
            node.childrenCost += change;

            if (!budgets.layout(getLayoutCost(node))) {
                return false;
            }

            change *= node.layoutFactor;
        }

        return true;
    }

    function changeLayoutFactor(elementNode: ElementNodeI, layoutFactor: number) {
        const previousCost = getLayoutCost(elementNode);

        elementNode.layoutFactor = layoutFactor;

        const cost = getLayoutCost(elementNode);

        return budgets.layout(cost) && changeLayoutCost(elementNode.parent, cost - previousCost);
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

    function checkOptionLength(option: ElementNodeI, addedLength: number) {
        const optionNodes = listNodes(option);

        if (budgets.work(optionNodes.length) && measureText(optionNodes) + addedLength > MAXIMUM_OPTION_LENGTH) {
            throw new Error(`The text of an 'option' can have at most ${MAXIMUM_OPTION_LENGTH} characters.`);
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

        if (!budgets.work(CREATE_WORK + allowedText.length / CHARACTERS_PER_WORK) || !budgets.reserve('textNodes', 1)) {
            return;
        }

        if (budgets.reserve('text', allowedText.length)) {
            nodes.set(nodeId, {
                fullText: allowedText,
                node: dom.createTextNode(document, ''),
                nodeId,
                parent: null,
                textLength: allowedText.length,
                writtenText: '',
            });
        }
    }

    function detachNode(node: NodeType) {
        const {parent} = node;

        if (parent) {
            parent.children.delete(node);

            replaceChildHeight(parent, getHeight(node), 0);
            changeLayoutCost(parent, -getLayoutCost(node));

            fields.compareList(parent);

            node.parent = null;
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

        textDisplay.forget(node);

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

    function isConnected(elementNode: ElementNodeI) {
        let node = elementNode;

        while (node.parent) {
            node = node.parent;
        }

        return node === rootNode;
    }

    function isNodeId(value: unknown): value is number {
        return Number.isSafeInteger(value) && (value as number) > 0;
    }

    function markEvent(elementNode: ElementNodeI, sequence: number) {
        elementNode.lastSequence = sequence;

        fields.compareList(elementNode);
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

        let depth = 0;

        for (let node: ElementNodeI | null = parent; node && node !== rootNode; node = node.parent) {
            if (node === child) {
                throw new Error('A node cannot be inside itself.');
            }

            depth++;
        }

        if (depth + getHeight(child) > MAXIMUM_DEPTH) {
            throw new Error(`Elements can be at most ${MAXIMUM_DEPTH} deep.`);
        }

        const option = findPart(parent, 'option');

        const listParts = [findPart(parent, 'select'), option].filter((part) => part !== undefined);

        const isShown = isConnected(parent);
        const childNodes = child.parent || isShown || listParts.length > 0 ? listNodes(child) : [];

        if (childNodes.length > 0) {
            if (!budgets.work(childNodes.length)) {
                return;
            }

            for (const {tag} of listParts) {
                if (childNodes.some((node) => isElementNode(node) && node.tag === tag)) {
                    throw new Error(`The element '${tag}' cannot be inside another one.`);
                }
            }

            if (option && !(child.parent && findPart(child.parent, 'option') === option)) {
                checkOptionLength(option, measureText(childNodes));
            }
        }

        if (child.parent || isShown) {
            childNodes.forEach(textDisplay.add);
        }

        detachNode(child);

        if (!changeLayoutCost(parent, getLayoutCost(child))) {
            return;
        }

        child.parent = parent;

        parent.children.add(child);

        replaceChildHeight(parent, 0, getHeight(child));

        fields.compareList(parent);

        dom.insertBefore(parent.node, child.node, nextChild && nextChild.node);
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
        const {parent} = node;

        detachNode(node);

        listNodes(node).forEach(forgetNode);

        if (parent) {
            dom.removeChild(parent.node, node.node);
        }
    }

    function report(operationName: string, message: string) {
        const shortMessage = cutText(message, MAXIMUM_REPORT_LENGTH);

        if (shouldReport(`${operationName} ${shortMessage}`)) {
            post({kind: 'renderError', message: shortMessage, op: operationName, version: PROTOCOL_VERSION});
        }
    }

    function setAttributes(elementNode: ElementNodeI, values: unknown) {
        if (!checkAttributes(values)) {
            return;
        }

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

        const layoutFactor = getLayoutFactor(elementNode.tag, attributes.get('class') || '', declarations);

        if (
            (isDateField && !budgets.work(DATE_FIELD_WORK)) ||
            !changeTextLength(elementNode, textLength) ||
            !changeLayoutFactor(elementNode, layoutFactor)
        ) {
            return;
        }

        writeAttributes(elementNode, attributes);
        writeStyle(elementNode, declarations);

        fields.update(elementNode, wantedValues);
        fields.compareList(elementNode);

        changeFontStyle(elementNode, declarations);

        elementNode.hasValues = true;
    }

    function setText(node: NodeType, text: unknown) {
        if (isElementNode(node)) {
            throw new Error('The node is not a text.');
        }

        const allowedText = toAllowedText('setText', text);

        const option = node.parent && findPart(node.parent, 'option');

        if (option) {
            checkOptionLength(option, allowedText.length - node.textLength);
        }

        const previousCost = getLayoutCost(node);

        if (!budgets.work(allowedText.length / CHARACTERS_PER_WORK) || !changeTextLength(node, allowedText.length)) {
            return;
        }

        if (changeLayoutCost(node.parent, getLayoutCost(node) - previousCost)) {
            fields.compareList(node.parent);

            node.fullText = allowedText;

            textDisplay.add(node);
        }
    }

    function takeTime() {
        const now = performance.now();

        budgets.time(now - checkedAt);

        checkedAt = now;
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

    return {apply, findElement, markEvent, readTarget};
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
