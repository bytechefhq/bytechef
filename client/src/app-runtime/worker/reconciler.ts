import {type ReactNode, createContext} from 'react';
import createReconciler from 'react-reconciler';
import {ConcurrentRoot, DefaultEventPriority, DiscreteEventPriority, NoEventPriority} from 'react-reconciler/constants';

import {reportError} from './errors';
import {acknowledgeEvent, queueOperation, sendOperations} from './operationQueue';

import type {AttributeValueType, AttributesType, EventMessageI, EventTypeType, StyleType} from './protocol';

type PropsType = Record<string, unknown>;

interface TextNodeI {
    id: number;
    parent: ElementNodeI | null;
}

interface ElementNodeI extends TextNodeI {
    attributes: AttributesType;
    handle: {focus: () => void; scrollIntoView: () => void};
    props: PropsType;
}

const HANDLER_NAMES: Record<EventTypeType, string[]> = {
    change: ['onChange'],
    click: ['onClick'],
    dblclick: ['onDoubleClick'],
    focusin: ['onFocus'],
    focusout: ['onBlur'],
    input: ['onInput', 'onChange'],
    keydown: ['onKeyDown'],
    submit: ['onSubmit'],
};

const IGNORED_PROPS = ['children', 'key', 'ref'];

const container = {id: 0, parent: null} as ElementNodeI;

const elementNodes = new Map<number, ElementNodeI>();

let lastNodeId = 0;
let updatePriority = NoEventPriority;

const doNothing = () => undefined;
const returnFalse = () => false;
const returnNull = () => null;

const reconciler = createReconciler({
    HostTransitionContext: createContext(null),
    NotPendingTransition: null,
    afterActiveInstanceBlur: doNothing,
    appendChild,
    appendChildToContainer: appendChild,
    appendInitialChild: appendChild,
    beforeActiveInstanceBlur: doNothing,
    cancelTimeout: clearTimeout,
    clearContainer: doNothing,
    commitTextUpdate: (node: TextNodeI, previousText: string, text: string) =>
        queueOperation(['setText', node.id, text]),
    commitUpdate: updateElement,
    createInstance: createElementNode,
    createTextInstance: createTextNode,
    detachDeletedInstance: (node: ElementNodeI) => elementNodes.delete(node.id),
    finalizeInitialChildren: returnFalse,
    getChildHostContext: (context: unknown) => context,
    getCurrentUpdatePriority: () => updatePriority,
    getInstanceFromNode: returnNull,
    getInstanceFromScope: returnNull,
    getPublicInstance: (node: ElementNodeI) => node.handle,
    getRootHostContext: () => ({}),
    getSuspendedCommitReason: returnNull,
    hideInstance: (node: ElementNodeI) => queueOperation(['hide', node.id, true]),
    hideTextInstance: (node: TextNodeI) => queueOperation(['setText', node.id, '']),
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
    suspendInstance: doNothing,
    trackSchedulerEvent: doNothing,
    unhideInstance: (node: ElementNodeI) => queueOperation(['hide', node.id, false]),
    unhideTextInstance: (node: TextNodeI, text: string) => queueOperation(['setText', node.id, text]),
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

    acknowledgeEvent(message.sequence);

    updatePriority = DiscreteEventPriority;

    try {
        for (const handlerName of HANDLER_NAMES[message.type]) {
            callHandlers(path, handlerName, message);
        }
    } finally {
        updatePriority = NoEventPriority;
    }

    reconciler.flushSyncWork();

    sendOperations();
}

function appendChild(parent: ElementNodeI, child: TextNodeI) {
    child.parent = parent;

    queueOperation(['append', parent.id, child.id]);
}

function callHandlers(path: ElementNodeI[], handlerName: string, message: EventMessageI) {
    const {ctrlKey, key, metaKey, shiftKey, target, type} = message;

    let isStopped = false;

    const event = {
        ctrlKey,
        currentTarget: target,
        defaultPrevented: false,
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

function createElementNode(tag: string, props: PropsType) {
    const id = ++lastNodeId;

    const node: ElementNodeI = {
        attributes: toAttributes(props),
        handle: {
            focus: () => {
                queueOperation(['focus', id]);
                sendOperations();
            },
            scrollIntoView: () => {
                queueOperation(['scrollIntoView', id]);
                sendOperations();
            },
        },
        id,
        parent: null,
        props,
    };

    elementNodes.set(id, node);

    queueOperation(['create', id, tag]);

    if (Object.keys(node.attributes).length > 0) {
        queueOperation(['attributes', id, node.attributes]);
    }

    return node;
}

function createTextNode(text: string): TextNodeI {
    const id = ++lastNodeId;

    queueOperation(['createText', id, text]);

    return {id, parent: null};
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

function insertChildBefore(parent: ElementNodeI, child: TextNodeI, nextChild: TextNodeI) {
    child.parent = parent;

    queueOperation(['insertBefore', parent.id, child.id, nextChild.id]);
}

function isSendable(value: unknown): value is boolean | null | number | string {
    return value === null || ['boolean', 'number', 'string'].includes(typeof value);
}

function removeChild(parent: ElementNodeI, child: TextNodeI) {
    child.parent = null;

    queueOperation(['remove', child.id]);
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

function updateElement(node: ElementNodeI, tag: string, previousProps: PropsType, props: PropsType) {
    const attributes = toAttributes(props);

    node.props = props;

    if (JSON.stringify(attributes) !== JSON.stringify(node.attributes)) {
        node.attributes = attributes;

        queueOperation(['attributes', node.id, attributes]);
    }
}
