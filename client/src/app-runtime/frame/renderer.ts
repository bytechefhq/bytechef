import {WRONG_ADDRESS_MESSAGE, parseLinkAddress} from '../shared/linkAddress';
import {
    type ChartDescriptionType,
    type EventTargetI,
    type FileEventDetailType,
    type FileFieldDescriptionI,
    PROTOCOL_VERSION,
    type UiMessageI,
} from '../worker/protocol';
import {
    DATE_TYPES,
    FILE_FIELD_TAG,
    ICON_TAG,
    MAXIMUM_FIELD_LENGTH,
    PICTURE_TAG,
    TAGS,
    toAppIdentifier,
} from './allowlist';
import {
    createAttributeCheck,
    getDefaultAttributes,
    isRecord,
    isWithoutEffect,
    quoteName,
    translateAttributes,
} from './attributes';
import {type TallyType, createAllowance, createBudgets} from './budgets';
import {getMarkCount, isDrawnChart} from './charts/chartLayout';
import {type ChartI, createChart} from './charts/createChart';
import {MAXIMUM_CHARACTERS, readChartDescription} from './charts/readChartDescription';
import {captureDomFunctions} from './domFunctions';
import {createFields} from './fields';
import {createFileField} from './files/createFileField';
import {type ShownDescriptionType, createPictures} from './files/createPicture';
import {createPlaces} from './files/createPlaces';
import {createSavedFiles} from './files/createSavedFiles';
import {
    readFileFieldDescription,
    readIconDescription,
    readPictureDescription,
    readSavedFileDescription,
} from './files/readDescription';
import {getLayoutCost, getLayoutFactor} from './layoutCost';
import {createLongTexts} from './longTexts';
import {
    type ElementNodeI,
    type NodeType,
    type TextNodeI,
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

import type {FileRequestsI} from './files/fileRequests';
import type {RendererMessageType} from './frameProtocol';

export interface RendererFilesI {
    requests: FileRequestsI;
    sendEvent: (elementNode: ElementNodeI, detail: FileEventDetailType) => void;
}

const MAXIMUM_DEPTH = 64;
const MAXIMUM_REPORT_LENGTH = 300;

const CHARACTERS_PER_WORK = 10;
const CHART_WORK = 500;
const CREATE_WORK = 10;
const DATE_FIELD_WORK = 200;
const DISPLAY_ATTRIBUTES = ['class', 'hidden'];
const EMPTY_ALT_MESSAGE = "A picture needs a text in 'alt' that says what it shows.";
const FILE_FIELD_BARRIER_TAGS = ['select', 'option', 'textarea', 'label'];
const FOCUS_GUARD_TIME = 500;
const MARK_WORK = 10;
const MARKS_PER_REDRAW = 50;
const REDRAWN_MARKS = 20_000;
const SENTENCE_WORK = 10;

const CHART_TAG = 'chart';
const PLAIN_TEXT_TAGS = ['select', 'option', 'textarea'];
const TOO_MANY_CHARTS_MESSAGE = 'The app shows too many charts at once';
const TOO_MANY_FILE_FIELDS_MESSAGE = 'The app shows too many file fields at once.';
const TOO_MANY_PICTURES_MESSAGE = 'The app shows too many pictures at once.';
const WRONG_ICON_MESSAGE = 'The size of the app icon is not valid.';

export function createRenderer(root: HTMLElement, post: (message: RendererMessageType) => void, files: RendererFilesI) {
    const dom = captureDomFunctions();

    const budgets = createBudgets((budget) => {
        end();

        post({budget, kind: 'budgetExceeded', version: PROTOCOL_VERSION});
    });
    const fields = createFields(dom, (message) => report('attributes', message), budgets.work);
    const shouldReport = createReportFilter();
    const takeRedrawnMarks = createAllowance(REDRAWN_MARKS, REDRAWN_MARKS);

    const changedCharts = new Set<ElementNodeI>();
    const charts = new Map<ChartI, ElementNodeI>();
    const domNodes = new WeakMap<Node, NodeType>();
    const fileFieldPlaces = createPlaces<FileFieldDescriptionI>({
        reportFull: () => report('attributes', TOO_MANY_FILE_FIELDS_MESSAGE),
        show: ({fileField}, description) => fileField?.show(description),
        takePlace: (elementNode) => takeOnePlace(elementNode, 'fileFields'),
    });
    const nodes = new Map<number, NodeType>();
    const picturePlaces = createPlaces<ShownDescriptionType>({
        reportFull: () => report('attributes', TOO_MANY_PICTURES_MESSAGE),
        show: ({picture}, description) => picture?.show(description),
        takePlace: (elementNode) => takeOnePlace(elementNode, 'pictures'),
    });
    const pictures = createPictures(dom, files.requests);
    const rootNode = createElementNode(0, root, 'div');
    const savedFiles = createSavedFiles(files.requests, (button, detail) => {
        if (nodes.get(button.nodeId) === button) {
            files.sendEvent(button, detail);
        }
    });
    const waitingCharts = new Map<ElementNodeI, ChartDescriptionType>();

    const longTexts = createLongTexts(
        dom,
        rootNode,
        (node) => domNodes.get(node),
        (message) => report('text', message)
    );

    domNodes.set(root, rootNode);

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
    let hasFreePlaces = false;
    let hasReported = false;
    let hasTextChanges = false;
    let scrolledNode: ElementNodeI | undefined;

    function apply(message: UiMessageI) {
        hasReported = false;

        if (budgets.isExceeded() || !budgets.startMessage()) {
            return false;
        }

        checkedAt = performance.now();

        if (!isRecord(message) || message.kind !== 'ui' || message.version !== PROTOCOL_VERSION) {
            report('ui', 'The message is not valid.');

            return false;
        }

        const operations: unknown = message.operations;

        if (!Array.isArray(operations)) {
            report('ui', 'The message has no list of operations.');

            return false;
        }

        if (!budgets.takeOperations(operations.length)) {
            return false;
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
            showLongTexts();
            fileFieldPlaces.showWaiting();
            picturePlaces.showWaiting();
            attempt('attributes', () => fields.write(acknowledgedSequence));
            drawCharts();
            attempt('focus', moveFocus);

            dom.getBoundingClientRect(root);

            takeTime();
        }

        return !hasReported && !budgets.isExceeded() && rootNode.children.size > 0;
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

    function changeOwnLayoutCost(
        elementNode: ElementNodeI,
        change: Partial<Pick<ElementNodeI, 'chartMarks' | 'layoutFactor'>>
    ) {
        const previousCost = getLayoutCost(elementNode);

        Object.assign(elementNode, change);

        const cost = getLayoutCost(elementNode);

        return budgets.layout(cost) && changeLayoutCost(elementNode.parent, cost - previousCost);
    }

    function changeChildText(parent: ElementNodeI, amount: number) {
        parent.childTextLength += amount;

        if (parent.tag === 'textarea' && amount !== 0) {
            writeAttributes(parent, withLock(parent, parent.attributes));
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

    function checkOptionLength(option: ElementNodeI, addedLength: number) {
        const optionNodes = listNodes(option);

        return budgets.work(optionNodes.length) && budgets.option(measureText(optionNodes) + addedLength);
    }

    function checkText(text: unknown): asserts text is string {
        if (typeof text !== 'string') {
            throw new Error('The text is not valid.');
        }
    }

    function createChartElement(nodeId: number) {
        const elementNode = createElementNode(nodeId, dom.createElement(document, 'div'), CHART_TAG);

        elementNode.chart = createChart(dom, elementNode.node, takesRedraw);

        charts.set(elementNode.chart, elementNode);
        nodes.set(nodeId, elementNode);
        domNodes.set(elementNode.node, elementNode);
    }

    function createElement(nodeId: unknown, tag: unknown) {
        checkNewId(nodeId);

        if (typeof tag !== 'string') {
            throw new Error('The new element has no tag.');
        }

        if (!budgets.work(CREATE_WORK) || !budgets.reserve('elements', 1)) {
            return;
        }

        if (tag === CHART_TAG) {
            createChartElement(nodeId);

            return;
        }

        if (tag === FILE_FIELD_TAG) {
            createFileFieldElement(nodeId);

            return;
        }

        if (tag === PICTURE_TAG || tag === ICON_TAG) {
            createPictureElement(nodeId, tag);

            return;
        }

        if (!TAGS.has(tag)) {
            report('create', `The element ${quoteName(tag)} is not available in an app.`);
        }

        const allowedTag = TAGS.has(tag) ? tag : 'span';

        const elementNode = createElementNode(nodeId, dom.createElement(document, allowedTag), allowedTag);

        nodes.set(nodeId, elementNode);
        domNodes.set(elementNode.node, elementNode);

        writeAttributes(elementNode, getDefaultAttributes(allowedTag));
    }

    function createFileFieldElement(nodeId: number) {
        const elementNode = createElementNode(nodeId, dom.createElement(document, 'div'), FILE_FIELD_TAG);

        elementNode.fileField = createFileField(dom, elementNode.node, {
            boxId: `file-field-${nodeId}`,
            requests: files.requests,
            sendEvent: (detail) => files.sendEvent(elementNode, detail),
        });

        nodes.set(nodeId, elementNode);
        domNodes.set(elementNode.node, elementNode);
    }

    function createPictureElement(nodeId: number, tag: string) {
        const elementNode = createElementNode(nodeId, dom.createElement(document, 'div'), tag);

        elementNode.picture = pictures.create(elementNode.node);

        if (tag === ICON_TAG) {
            dom.setAttribute(elementNode.node, 'aria-hidden', 'true');
        }

        nodes.set(nodeId, elementNode);
        domNodes.set(elementNode.node, elementNode);
    }

    function createText(nodeId: unknown, text: unknown) {
        checkNewId(nodeId);

        checkText(text);

        if (
            !budgets.work(CREATE_WORK + text.length / CHARACTERS_PER_WORK) ||
            !budgets.reserve('textNodes', 1) ||
            !budgets.reserve('text', text.length) ||
            !budgets.rareCharacters(text)
        ) {
            return;
        }

        const textNode: TextNodeI = {
            isReplaced: false,
            node: dom.createTextNode(document, text),
            nodeId,
            parent: null,
            text,
            textLength: text.length,
        };

        nodes.set(nodeId, textNode);
        domNodes.set(textNode.node, textNode);
    }

    function detachNode(node: NodeType) {
        const {parent} = node;

        if (parent) {
            parent.children.delete(node);

            replaceChildHeight(parent, getHeight(node), 0);

            if (!isElementNode(node)) {
                changeChildText(parent, -node.textLength);
            }

            changeLayoutCost(parent, -getLayoutCost(node));

            fields.compareList(parent);

            node.parent = null;
        }
    }

    function drawCharts() {
        if (hasFreePlaces && budgets.work(waitingCharts.size)) {
            for (const [elementNode, description] of waitingCharts) {
                if (takeChartPlace(elementNode, description)) {
                    showInChart(elementNode, description);
                }
            }

            hasFreePlaces = false;
        }

        if ([...changedCharts].some((elementNode) => waitingCharts.has(elementNode))) {
            report('attributes', `${TOO_MANY_CHARTS_MESSAGE}.`);
        }

        for (const elementNode of changedCharts) {
            const {chart, chartMarks} = elementNode;

            if (chart && budgets.work(chartMarks > 0 ? CHART_WORK + MARK_WORK * chartMarks : SENTENCE_WORK)) {
                attempt('attributes', chart.draw);

                takeTime();
            }

            if (budgets.isExceeded()) {
                return;
            }
        }

        changedCharts.clear();
    }

    function end() {
        for (const chart of charts.keys()) {
            chart.remove();
        }

        for (const node of nodes.values()) {
            if (isElementNode(node)) {
                node.fileField?.remove();
            }
        }

        pictures.end();
        savedFiles.end();
    }

    function findElement(target: EventTarget | null) {
        let node = target instanceof Node ? target : null;

        while (node) {
            const elementNode = domNodes.get(node);

            if (elementNode && elementNode !== rootNode && isElementNode(elementNode)) {
                return elementNode;
            }

            node = dom.parentNode.read(node);
        }

        return undefined;
    }

    function forgetNode(node: NodeType) {
        nodes.delete(node.nodeId);

        changeTextLength(node, 0);

        domNodes.delete(node.node);

        if (isElementNode(node)) {
            budgets.reserve('elements', -1);

            releaseTallies(node);

            fields.forget(node);

            if (node.chart) {
                node.chart.remove();

                changedCharts.delete(node);
                charts.delete(node.chart);
                waitingCharts.delete(node);
            }

            node.fileField?.remove();
            node.picture?.remove();

            fileFieldPlaces.forget(node);
            picturePlaces.forget(node);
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

    function markEvent(elementNode: ElementNodeI, sequence: number) {
        elementNode.lastSequence = sequence;

        fields.compareList(elementNode);
    }

    function moveFocus() {
        if ((!focusedNode && !scrolledNode) || !dom.hasFocus(document)) {
            return;
        }

        if (focusedNode && nodes.get(focusedNode.nodeId) === focusedNode) {
            if (focusedNode.fileField) {
                focusedNode.fileField.focus();
            } else {
                dom.focus(focusedNode.node, {preventScroll: true});
            }

            focusedNode.focusedAt = performance.now();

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

        if (parent.chart) {
            throw new Error('A chart cannot have children.');
        }

        if (parent.fileField) {
            throw new Error('A file field cannot have children.');
        }

        if (parent.picture) {
            throw new Error(`${getPictureName(parent)} cannot have children.`);
        }

        const option = findPart(parent, 'option');

        const listParts = [findPart(parent, 'select'), option].filter((part) => part !== undefined);
        const fileFieldBarrier = FILE_FIELD_BARRIER_TAGS.find((tag) => findPart(parent, tag));
        const plainTextPart = PLAIN_TEXT_TAGS.find((tag) => findPart(parent, tag));

        if (child.parent || fileFieldBarrier) {
            const childNodes = listNodes(child);

            if (!budgets.work(childNodes.length)) {
                return;
            }

            if (plainTextPart && childNodes.some((node) => isElementNode(node) && node.chart)) {
                throw new Error(`A chart cannot be inside the element '${plainTextPart}'.`);
            }

            if (fileFieldBarrier && childNodes.some((node) => isElementNode(node) && node.fileField)) {
                throw new Error(`A file field cannot be inside the element '${fileFieldBarrier}'.`);
            }

            const pictureNode = childNodes.filter(isElementNode).find((node) => node.picture);

            if (plainTextPart && pictureNode) {
                throw new Error(`${getPictureName(pictureNode)} cannot be inside the element '${plainTextPart}'.`);
            }

            for (const {tag} of listParts) {
                if (childNodes.some((node) => isElementNode(node) && node.tag === tag)) {
                    throw new Error(`The element '${tag}' cannot be inside another one.`);
                }
            }

            if (
                option &&
                !(child.parent && findPart(child.parent, 'option') === option) &&
                !checkOptionLength(option, measureText(childNodes))
            ) {
                return;
            }
        }

        detachNode(child);

        if (!changeLayoutCost(parent, getLayoutCost(child))) {
            return;
        }

        child.parent = parent;

        parent.children.add(child);

        replaceChildHeight(parent, 0, getHeight(child));

        if (!isElementNode(child)) {
            changeChildText(parent, child.textLength);
        }

        fields.compareList(parent);

        dom.insertBefore(parent.node, child.node, nextChild && nextChild.node);

        hasTextChanges = true;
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

    function readLinkAddress({tag}: ElementNodeI, {linkAddress}: Record<string, unknown>) {
        if (tag !== 'a' || isWithoutEffect('linkAddress', linkAddress)) {
            return undefined;
        }

        const url = parseLinkAddress(linkAddress);

        if (!url) {
            report('attributes', WRONG_ADDRESS_MESSAGE);
        }

        return url?.href;
    }

    function readSavedFile({tag}: ElementNodeI, {savedFile}: Record<string, unknown>) {
        if (tag !== 'button' || isWithoutEffect('savedFile', savedFile)) {
            return undefined;
        }

        const description = readSavedFileDescription(savedFile);

        if (!description) {
            report('attributes', 'The description of the saved file is not valid.');
        }

        return description;
    }

    function refuseOtherAttributes(values: Record<string, unknown>, ownName: string, elementName: string) {
        for (const name of Object.keys(values)) {
            if (name !== ownName && values[name] !== null && values[name] !== undefined) {
                report('attributes', `The attribute ${quoteName(name)} is not available in ${elementName}.`);
            }
        }
    }

    function releaseTallies(elementNode: ElementNodeI) {
        for (const [tally, amount] of elementNode.tallies) {
            budgets.release(tally, amount);
        }

        elementNode.tallies = [];

        hasFreePlaces ||= elementNode.chart !== undefined;
    }

    function removeNode(node: NodeType) {
        const {parent} = node;

        detachNode(node);

        listNodes(node).forEach(forgetNode);

        if (parent) {
            dom.removeChild(parent.node, node.node);

            hasTextChanges = true;
        }
    }

    function report(operationName: string, message: string) {
        hasReported = true;

        const shortMessage = cutText(message, MAXIMUM_REPORT_LENGTH);

        if (shouldReport(`${operationName} ${shortMessage}`)) {
            post({kind: 'renderError', message: shortMessage, op: operationName, version: PROTOCOL_VERSION});
        }
    }

    function saveFile(button: ElementNodeI) {
        if (button.savedFile) {
            savedFiles.save(button, button.savedFile);
        }
    }

    function setAttributes(elementNode: ElementNodeI, values: unknown) {
        if (!checkAttributes(values)) {
            return;
        }

        if (elementNode.chart) {
            setChart(elementNode, values);

            return;
        }

        if (elementNode.fileField) {
            setFileField(elementNode, values);

            return;
        }

        if (elementNode.picture) {
            setPicture(elementNode, values);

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

        const linkAddress = readLinkAddress(elementNode, values);
        const savedFile = readSavedFile(elementNode, values);
        const wantedValues = fields.toWantedValues(elementNode, values);

        const texts = [
            ...attributes.values(),
            ...declarations.flat(),
            ...[
                linkAddress ?? [],
                savedFile ? (values.savedFile as string) : [],
                wantedValues.defaultValue ?? [],
                wantedValues.value ?? [],
            ].flat(),
        ];

        const textLength = texts.reduce((sum, text) => sum + text.length, 0);

        const isDateField = elementNode.tag === 'input' && DATE_TYPES.includes(attributes.get('type') || '');

        const layoutFactor = getLayoutFactor(elementNode.tag, attributes.get('class') || '', declarations);

        if (
            (isDateField && !budgets.work(DATE_FIELD_WORK)) ||
            !changeTextLength(elementNode, textLength) ||
            !texts.every(budgets.rareCharacters) ||
            !changeOwnLayoutCost(elementNode, {layoutFactor})
        ) {
            return;
        }

        const styleDisplay = declarations
            .find(([property]) => property === 'display')?.[1]
            .trim()
            .toLowerCase();

        hasTextChanges ||=
            elementNode.styleDisplay !== styleDisplay ||
            DISPLAY_ATTRIBUTES.some((name) => elementNode.attributes.get(name) !== attributes.get(name));

        elementNode.isReadOnly = attributes.has('readonly');
        elementNode.linkAddress = linkAddress;
        elementNode.savedFile = savedFile;
        elementNode.styleDisplay = styleDisplay;
        elementNode.valueLength = fields.measureValue(values);

        writeAttributes(elementNode, withLock(elementNode, attributes));
        writeStyle(elementNode, declarations);

        fields.update(elementNode, wantedValues);
        fields.compareList(elementNode);

        elementNode.hasValues = true;
    }

    function setChart(elementNode: ElementNodeI, values: Record<string, unknown>) {
        refuseOtherAttributes(values, 'chart', 'a chart');

        const text = values.chart;

        if (text !== undefined && text === elementNode.chartText) {
            return;
        }

        const description = readChartDescription(text);

        if (!description) {
            report('attributes', 'The description of the chart is not valid.');

            return;
        }

        const keptText = (text as string).length > MAXIMUM_CHARACTERS ? JSON.stringify(description) : (text as string);

        if (
            keptText === elementNode.chartText ||
            !changeTextLength(elementNode, keptText.length) ||
            !listChartTexts(description).every(budgets.rareCharacters)
        ) {
            return;
        }

        elementNode.chartText = keptText;

        releaseTallies(elementNode);

        if (takeChartPlace(elementNode, description)) {
            showInChart(elementNode, description);
        } else {
            waitingCharts.set(elementNode, description);

            showInChart(elementNode, {message: TOO_MANY_CHARTS_MESSAGE, title: description.title});
        }
    }

    function setFileField(elementNode: ElementNodeI, values: Record<string, unknown>) {
        refuseOtherAttributes(values, 'fileField', 'a file field');

        const text = values.fileField;

        if (text !== undefined && text === elementNode.fileFieldText) {
            return;
        }

        const description = readFileFieldDescription(text);

        if (
            !changeTextLength(elementNode, description ? (text as string).length : 0) ||
            (description && !budgets.rareCharacters(description.labelText))
        ) {
            return;
        }

        elementNode.fileFieldText = description && (text as string);

        if (description) {
            if (fileFieldPlaces.take(elementNode, description)) {
                elementNode.fileField?.show(description);
            }

            return;
        }

        report('attributes', 'The description of the file field is not valid.');

        releaseTallies(elementNode);

        fileFieldPlaces.forget(elementNode);

        elementNode.fileField?.hide();
    }

    function setPicture(elementNode: ElementNodeI, values: Record<string, unknown>) {
        const isIcon = elementNode.tag === ICON_TAG;

        const ownName = isIcon ? 'icon' : 'picture';

        refuseOtherAttributes(values, ownName, getPictureName(elementNode).toLowerCase());

        const text = values[ownName];

        if (text !== undefined && text === elementNode.pictureText) {
            return;
        }

        const description = isIcon ? readIconDescription(text) : readPictureDescription(text);

        const {alt, fileId} = description ?? {};

        if (
            !changeTextLength(elementNode, description ? (text as string).length : 0) ||
            (alt !== undefined && !budgets.rareCharacters(alt))
        ) {
            return;
        }

        elementNode.pictureText = description && (text as string);

        if (!description) {
            report('attributes', isIcon ? WRONG_ICON_MESSAGE : 'The description of the picture is not valid.');
        } else if (alt?.trim() === '') {
            report('attributes', EMPTY_ALT_MESSAGE);
        }

        if (description && fileId !== null) {
            elementNode.picture?.show(description, picturePlaces.take(elementNode, description));

            return;
        }

        releaseTallies(elementNode);

        picturePlaces.forget(elementNode);

        if (description) {
            elementNode.picture?.show(description);
        } else {
            elementNode.picture?.hide();
        }
    }

    function setText(node: NodeType, text: unknown) {
        if (isElementNode(node)) {
            throw new Error('The node is not a text.');
        }

        checkText(text);

        const option = node.parent && findPart(node.parent, 'option');

        const previousCost = getLayoutCost(node);
        const previousLength = node.textLength;

        if (
            (option && !checkOptionLength(option, text.length - node.textLength)) ||
            !budgets.work(text.length / CHARACTERS_PER_WORK) ||
            !changeTextLength(node, text.length) ||
            !budgets.rareCharacters(text) ||
            !changeLayoutCost(node.parent, getLayoutCost(node) - previousCost)
        ) {
            return;
        }

        if (node.parent) {
            changeChildText(node.parent, text.length - previousLength);
        }

        fields.compareList(node.parent);

        node.isReplaced = false;
        node.text = text;

        dom.textData.write(node.node, text);

        longTexts.forget(node);

        hasTextChanges = true;
    }

    function showInChart(elementNode: ElementNodeI, description: ChartDescriptionType) {
        if (changeOwnLayoutCost(elementNode, {chartMarks: getMarkCount(description)})) {
            elementNode.chart?.show(description);

            changedCharts.add(elementNode);
        }
    }

    function showLongTexts() {
        if (hasTextChanges && budgets.work(nodes.size)) {
            hasTextChanges = false;

            attempt('text', () => longTexts.show(budgets.getCount('text')));
        }
    }

    function takeChartPlace(elementNode: ElementNodeI, description: ChartDescriptionType) {
        const places: [tally: TallyType, amount: number][] = [
            ['charts', 1],
            ['chartMarks', getMarkCount(description)],
        ];

        for (const [tally, amount] of places) {
            if (!budgets.take(tally, amount)) {
                releaseTallies(elementNode);

                return false;
            }

            elementNode.tallies.push([tally, amount]);
        }

        waitingCharts.delete(elementNode);

        return true;
    }

    function takeOnePlace({tallies}: ElementNodeI, tally: TallyType) {
        if (tallies.length > 0) {
            return true;
        }

        if (!budgets.take(tally, 1)) {
            return false;
        }

        tallies.push([tally, 1]);

        return true;
    }

    function takesInsertion(elementNode: ElementNodeI, event: InputEvent) {
        const isTaken = fields.takesInsertion(elementNode, event);

        if (!isTaken) {
            report(
                'input',
                `A field can have at most ${MAXIMUM_FIELD_LENGTH} characters. The longer text was not inserted.`
            );
        }

        return isTaken;
    }

    function takesRedraw(chart: ChartI) {
        const elementNode = charts.get(chart);

        return elementNode !== undefined && takeRedrawnMarks(MARKS_PER_REDRAW + elementNode.chartMarks);
    }

    function takeTime() {
        const now = performance.now();

        budgets.time(now - checkedAt);

        checkedAt = now;
    }

    function wasFocusedByApp({focusedAt}: ElementNodeI, time: number) {
        return focusedAt !== undefined && time - focusedAt < FOCUS_GUARD_TIME;
    }

    function withLock(elementNode: ElementNodeI, attributes: ReadonlyMap<string, string>) {
        const lockedAttributes = new Map(attributes);

        if (fields.isTooLong(elementNode) || elementNode.isReadOnly) {
            lockedAttributes.set('readonly', '');
        } else {
            lockedAttributes.delete('readonly');
        }

        return lockedAttributes;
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

    return {apply, end, findElement, markEvent, readTarget, report, saveFile, takesInsertion, wasFocusedByApp};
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

function getPictureName({tag}: ElementNodeI) {
    return tag === ICON_TAG ? 'An app icon' : 'A picture';
}

function listChartTexts(description: ChartDescriptionType) {
    const {note = '', title} = description;

    return isDrawnChart(description)
        ? [title, note, ...description.categories, ...description.series.map(({label}) => label)]
        : [title, note, description.message];
}
