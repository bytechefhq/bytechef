import {type ReactNode, createContext} from 'react';
import createReconciler from 'react-reconciler';
import {ConcurrentRoot, DefaultEventPriority, DiscreteEventPriority, NoEventPriority} from 'react-reconciler/constants';

import {reportError} from './errors';
import {acknowledgeEvent, holdMessages, queueOperation, sendOperations} from './operationQueue';
import {hasLines} from './sourceLines';

import type {AttributeValueType, AttributesType, EventMessageI, EventTypeType, StyleType} from './protocol';

type PropsType = Record<string, unknown>;

export interface FiberI {
    key: string | null;
    memoizedProps: unknown;
    return: FiberI | null;
    type: unknown;
}

interface NodeI {
    id: number;
    isHidden: boolean;
    isSent: boolean;
    parent: ElementNodeI | null;
}

interface ElementNodeI extends NodeI {
    attributes: AttributesType;
    children: NodeType[];
    fiber?: FiberI;
    handle: {focus: () => void; scrollIntoView: () => void};
    props: PropsType;
    tag: string;
}

interface TextNodeI extends NodeI {
    text: string;
}

type NodeType = ElementNodeI | TextNodeI;

const HANDLER_NAMES: Record<EventTypeType, string[]> = {
    change: ['onChange'],
    click: ['onClick'],
    dblclick: ['onDoubleClick'],
    file: ['onFile'],
    focusin: ['onFocus'],
    focusout: ['onBlur'],
    input: ['onInput', 'onChange'],
    keydown: ['onKeyDown'],
    submit: ['onSubmit'],
};

const IGNORED_PROPS = ['children', 'key', 'ref'];

const container = {children: [] as NodeType[], id: 0, isSent: true, parent: null} as unknown as ElementNodeI;

const elementNodes = new Map<number, ElementNodeI>();

let lastNodeId = 0;
let updatePriority = NoEventPriority;

const doNothing = () => undefined;
const returnFalse = () => false;
const returnNull = () => null;

const viewTransitionConfig = {
    addViewTransitionFinishedListener: doNothing,
    applyViewTransitionName: doNothing,
    cancelRootViewTransitionName: doNothing,
    cancelViewTransitionName: doNothing,
    createViewTransitionInstance: (name: string) => ({name}),
    hasInstanceAffectedParent: returnFalse,
    hasInstanceChanged: returnFalse,
    measureClonedInstance: returnNull,
    measureInstance: returnNull,
    restoreRootViewTransitionName: doNothing,
    restoreViewTransitionName: doNothing,
    startViewTransition: commitWithoutViewTransition,
    stopViewTransition: doNothing,
    suspendOnActiveViewTransition: doNothing,
    wasInstanceInViewport: returnFalse,
};

const fragmentConfig = {
    commitNewChildToFragmentInstance: doNothing,
    createFragmentInstance: returnNull,
    deleteChildFromFragmentInstance: doNothing,
    updateFragmentInstanceFiber: doNothing,
};

const reconciler = createReconciler({
    ...fragmentConfig,
    ...viewTransitionConfig,
    HostTransitionContext: createContext(null),
    NotPendingTransition: null,
    appendChild,
    appendChildToContainer: appendChild,
    appendInitialChild: (parent: ElementNodeI, child: NodeType) => placeChild(parent, child),
    beforeActiveInstanceBlur: doNothing,
    cancelTimeout: clearTimeout,
    clearContainer: doNothing,
    commitMount: doNothing,
    commitTextUpdate: (node: TextNodeI, previousText: string, text: string) => updateText(node, text),
    commitUpdate: updateElement,
    createInstance: createElementNode,
    createTextInstance: createTextNode,
    detachDeletedInstance: doNothing,
    finalizeInitialChildren: returnFalse,
    getChildHostContext: (context: unknown) => context,
    getCurrentUpdatePriority: () => updatePriority,
    getInstanceFromNode: returnNull,
    getInstanceFromScope: returnNull,
    getPublicInstance: (node: ElementNodeI) => node.handle,
    getRootHostContext: () => ({}),
    getSuspendedCommitReason: returnNull,
    hideInstance: (node: ElementNodeI) => setElementHidden(node, true),
    hideTextInstance: (node: TextNodeI) => setTextHidden(node, true),
    insertBefore: insertChildBefore,
    insertInContainerBefore: insertChildBefore,
    isPrimaryRenderer: true,
    maySuspendCommit: returnFalse,
    maySuspendCommitInSyncRender: returnFalse,
    maySuspendCommitOnUpdate: returnFalse,
    noTimeout: -1,
    preloadInstance: () => true,
    prepareForCommit: returnNull,
    preparePortalMount: doNothing,
    prepareScopeUpdate: doNothing,
    removeChild,
    removeChildFromContainer: removeChild,
    requestPostPaintCallback: doNothing,
    resetAfterCommit: sendOperations,
    resetFormInstance: doNothing,
    resetTextContent: doNothing,
    resolveEventTimeStamp: () => -1.1,
    resolveEventType: returnNull,
    resolveUpdatePriority: () => updatePriority || DefaultEventPriority,
    scheduleMicrotask: queueMicrotask,
    scheduleTimeout: setTimeout,
    setCurrentUpdatePriority: (priority: number) => {
        updatePriority = priority;
    },
    shouldAttemptEagerTransition: returnFalse,
    shouldSetTextContent: returnFalse,
    startSuspendingCommit: returnNull,
    supportsHydration: false,
    supportsMicrotasks: true,
    supportsMutation: true,
    supportsPersistence: false,
    supportsResources: false,
    supportsSingletons: false,
    supportsTestSelectors: false,
    suspendInstance: doNothing,
    trackSchedulerEvent: doNothing,
    unhideInstance: (node: ElementNodeI) => setElementHidden(node, false),
    unhideTextInstance: (node: TextNodeI) => setTextHidden(node, false),
    waitForCommitToBeReady: returnNull,
    warnsIfNotActing: false,
});

export function renderApp(element: ReactNode) {
    const reportRenderError = (error: unknown) => reportError(error, 'render');

    const root = reconciler.createContainer(
        container,
        ConcurrentRoot,
        null,
        false,
        null,
        '',
        reportRenderError,
        reportRenderError,
        doNothing,
        doNothing
    );

    reconciler.updateContainer(element, root, null, null);
}

export function dispatchEvent(message: EventMessageI) {
    const path = getPath(message.nodeId);

    const releaseMessages = holdMessages();

    try {
        updatePriority = DiscreteEventPriority;

        for (const handlerName of HANDLER_NAMES[message.type]) {
            callHandlers(path, handlerName, message);
        }

        updatePriority = NoEventPriority;

        reconciler.flushSyncWork();
    } finally {
        updatePriority = NoEventPriority;

        acknowledgeEvent(message.sequence);
        releaseMessages();
    }
}

export function getFiber(nodeId: number) {
    return elementNodes.get(nodeId)?.fiber;
}

function appendChild(parent: ElementNodeI, child: NodeType) {
    placeChild(parent, child);

    if (parent.isSent) {
        sendNode(child);
        queueOperation(['append', parent.id, child.id]);
    }
}

function callHandlers(path: ElementNodeI[], handlerName: string, message: EventMessageI) {
    const {ctrlKey, detail, key, metaKey, shiftKey, target, type} = message;

    let isStopped = false;

    const event = {
        ctrlKey,
        currentTarget: target,
        defaultPrevented: false,
        detail,
        key,
        metaKey,
        nativeEvent: {},
        persist: doNothing,
        preventDefault: () => {
            event.defaultPrevented = true;
        },
        shiftKey,
        stopPropagation: () => {
            isStopped = true;
        },
        target,
        type,
    };

    for (const {props} of path) {
        if (isStopped || props.disabled) {
            return;
        }

        const handler = props[handlerName];

        if (typeof handler === 'function') {
            try {
                handler(event);
            } catch (error) {
                reportError(error, 'event');
            }
        }
    }
}

function commitWithoutViewTransition(
    rootState: unknown,
    containerNode: unknown,
    transitionTypes: unknown,
    commitMutations: () => void,
    commitLayout: () => void,
    commitAfterMutations: () => void,
    commitRemainingWork: () => void
) {
    commitMutations();
    commitLayout();
    commitRemainingWork();

    return null;
}

function createElementNode(
    tag: string,
    props: PropsType,
    rootContainer: unknown,
    hostContext: unknown,
    fiber: FiberI
): ElementNodeI {
    const id = ++lastNodeId;

    return {
        attributes: toAttributes(props),
        children: [],
        ...(hasLines() && {fiber}),
        handle: {
            focus: () => sendToElement(['focus', id]),
            scrollIntoView: () => sendToElement(['scrollIntoView', id]),
        },
        id,
        isHidden: false,
        isSent: false,
        parent: null,
        props,
        tag,
    };
}

function createTextNode(text: string): TextNodeI {
    return {id: ++lastNodeId, isHidden: false, isSent: false, parent: null, text};
}

function detachChild(child: NodeType) {
    if (child.parent) {
        const {children} = child.parent;

        children.splice(children.indexOf(child), 1);

        child.parent = null;
    }
}

function forgetNode(node: NodeType) {
    node.isSent = false;

    if (isElementNode(node)) {
        elementNodes.delete(node.id);

        node.children.forEach(forgetNode);
    }
}

function getPath(nodeId: number) {
    const path: ElementNodeI[] = [];

    let node = elementNodes.get(nodeId) || null;

    while (node && node !== container) {
        path.push(node);

        node = node.parent;
    }

    return node === container ? path : [];
}

function insertChildBefore(parent: ElementNodeI, child: NodeType, nextChild: NodeType) {
    placeChild(parent, child, nextChild);

    if (parent.isSent) {
        sendNode(child);
        queueOperation(['insertBefore', parent.id, child.id, nextChild.id]);
    }
}

function isElementNode(node: NodeType): node is ElementNodeI {
    return 'children' in node;
}

function isSendable(value: unknown): value is boolean | null | number | string {
    return value === null || ['boolean', 'number', 'string'].includes(typeof value);
}

function placeChild(parent: ElementNodeI, child: NodeType, nextChild?: NodeType) {
    detachChild(child);

    const {children} = parent;

    children.splice(nextChild ? children.indexOf(nextChild) : children.length, 0, child);

    child.parent = parent;
}

function removeChild(parent: ElementNodeI, child: NodeType) {
    detachChild(child);

    if (child.isSent) {
        queueOperation(['remove', child.id]);
    }

    forgetNode(child);
}

function sendNode(node: NodeType) {
    if (node.isSent) {
        return;
    }

    node.isSent = true;

    if (!isElementNode(node)) {
        queueOperation(['createText', node.id, node.isHidden ? '' : node.text]);

        return;
    }

    elementNodes.set(node.id, node);

    queueOperation(['create', node.id, node.tag]);

    if (Object.keys(node.attributes).length > 0) {
        queueOperation(['attributes', node.id, node.attributes]);
    }

    for (const child of node.children) {
        sendNode(child);
        queueOperation(['append', node.id, child.id]);
    }
}

function sendToElement(operation: ['focus' | 'scrollIntoView', nodeId: number]) {
    if (elementNodes.has(operation[1])) {
        queueOperation(operation);
        sendOperations();
    }
}

function setElementHidden(node: ElementNodeI, isHidden: boolean) {
    node.isHidden = isHidden;

    updateAttributes(node);
}

function setTextHidden(node: TextNodeI, isHidden: boolean) {
    node.isHidden = isHidden;

    updateText(node, node.text);
}

function toAttributes(props: PropsType) {
    const attributes: AttributesType = {};

    for (const [name, value] of Object.entries(props)) {
        if (IGNORED_PROPS.includes(name)) {
            continue;
        }

        const attributeValue = name === 'style' ? toStyle(value) : toAttributeValue(value);

        if (attributeValue !== undefined) {
            attributes[name] = attributeValue;
        }
    }

    return attributes;
}

function toAttributeValue(value: unknown): AttributeValueType | undefined {
    if (isSendable(value)) {
        return value;
    }

    return Array.isArray(value) ? value.map(String) : undefined;
}

function toStyle(value: unknown) {
    if (typeof value !== 'object' || value === null) {
        return undefined;
    }

    const style: StyleType = {};

    for (const [name, item] of Object.entries(value)) {
        if (typeof item === 'number' || typeof item === 'string') {
            style[name] = item;
        }
    }

    return style;
}

function updateAttributes(node: ElementNodeI) {
    const attributes = toAttributes(node.props);

    if (node.isHidden) {
        attributes.style = {...(attributes.style as StyleType | undefined), display: 'none'};
    }

    if (JSON.stringify(attributes) !== JSON.stringify(node.attributes)) {
        node.attributes = attributes;

        if (node.isSent) {
            queueOperation(['attributes', node.id, attributes]);
        }
    }
}

function updateElement(node: ElementNodeI, tag: string, previousProps: PropsType, props: PropsType, fiber: FiberI) {
    node.props = props;

    if (hasLines()) {
        node.fiber = fiber;
    }

    updateAttributes(node);
}

function updateText(node: TextNodeI, text: string) {
    node.text = text;

    if (node.isSent) {
        queueOperation(['setText', node.id, node.isHidden ? '' : text]);
    }
}
