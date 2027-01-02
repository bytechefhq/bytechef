import {callServer} from './calls';
import {cutText} from './cutText';
import {UNREADABLE_ANSWER_MESSAGE} from './errors';
import {isFileValue, isUpload} from './files';
import {registerEveryTableLoad} from './tableWrites';

import type {RowIdType} from './protocol';

export interface LinkValueI {
    id: RowIdType;
    label: string;
    values: Record<string, unknown>;
}

export interface LinkChoicesI {
    error: Error | null;
    isLoading: boolean;
    isTruncated: boolean;
    options: LinkValueI[];
}

interface ChoicesRequestI {
    column: string;
    search: string;
    tableKey: string;
}

type ListenerType = (choices: LinkChoicesI) => void;

const LINK_FIELDS = ['id', 'label', 'values'];
const MAXIMUM_CHOICES = 50;
const MAXIMUM_REMEMBERED_LABEL_LENGTH = 200;
const MAXIMUM_REMEMBERED_LINKS = 10_000;
const MISSING_NAMES_MESSAGE =
    'LinkSelect needs \'tableKey\' and \'column\', such as tableKey="requests" column="customer".';

const rememberedLinks = new Set<string>();
const sharedLoads = new Map<string, ReturnType<typeof createSharedLoad>>();

export function followLinkChoices(request: ChoicesRequestI, listener: ListenerType) {
    const name = toLoadName(request);

    const sharedLoad = sharedLoads.get(name) || createSharedLoad(request, () => sharedLoads.delete(name));

    sharedLoads.set(name, sharedLoad);

    return sharedLoad.follow(listener);
}

export function getLinkLabel(id: RowIdType, label?: string) {
    return typeof label === 'string' && label.trim() !== '' ? label : `Entry ${id}`;
}

export function hasRememberedLink(column: string, id: RowIdType, label: string) {
    return rememberedLinks.has(toRememberedLink(column, id, label));
}

export function isLinkValue(value: unknown): value is LinkValueI {
    if (!isObject(value) || Object.keys(value).length !== LINK_FIELDS.length) {
        return false;
    }

    return isRowId(value.id) && typeof value.label === 'string' && isObject(value.values);
}

export function isObject(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function isRowId(value: unknown): value is RowIdType {
    return typeof value === 'number' || (typeof value === 'string' && value !== '');
}

export function joinSpaces(text: string) {
    return text.split(/\s+/).filter(Boolean).join(' ');
}

export function rememberLink(column: string, {id, label}: Pick<LinkValueI, 'id' | 'label'>) {
    const link = toRememberedLink(column, id, label);

    rememberedLinks.delete(link);
    rememberedLinks.add(link);

    if (rememberedLinks.size > MAXIMUM_REMEMBERED_LINKS) {
        const [oldestLink] = rememberedLinks;

        rememberedLinks.delete(oldestLink);
    }
}

export function retryLinkChoices(request: ChoicesRequestI) {
    const sharedLoad = sharedLoads.get(toLoadName(request));

    sharedLoad?.retry();
}

export function toIdName(column: string) {
    return `${column}Id`;
}

export function toLabel(value: unknown) {
    if (isLinkValue(value)) {
        return value.label;
    }

    return isFileValue(value) ? value.name : value;
}

export function toShortLinkLabel(id: RowIdType, label: string, maximumLength: number) {
    return cutText(joinSpaces(getLinkLabel(id, label)), maximumLength);
}

export function toSentValue(value: unknown) {
    if (isLinkValue(value)) {
        return value.id;
    }

    return isUpload(value) ? {uploadId: value.uploadId} : value;
}

export function toSentValues(values: Record<string, unknown>) {
    return isObject(values)
        ? Object.fromEntries(Object.entries(values).map(([name, value]) => [name, toSentValue(value)]))
        : values;
}

function createSharedLoad(request: ChoicesRequestI, forget: () => void) {
    const listeners = new Set<ListenerType>();

    let choices: LinkChoicesI | undefined;
    let isOpen = false;
    let isRemembered = false;
    let unregister: () => void = () => undefined;

    const load = async () => {
        if (isOpen) {
            isRemembered = true;

            return;
        }

        isOpen = true;

        if (choices?.error) {
            show({...choices, isLoading: true});
        }

        do {
            isRemembered = false;

            show(await loadChoices(request));
        } while (isRemembered && listeners.size > 0);

        isOpen = false;
    };

    const show = (nextChoices: LinkChoicesI) => {
        if (choices && !choices.error && JSON.stringify(choices) === JSON.stringify(nextChoices)) {
            return;
        }

        choices = nextChoices;

        listeners.forEach((listener) => listener(nextChoices));
    };

    return {
        follow: (listener: ListenerType) => {
            if (listeners.size === 0) {
                unregister = registerEveryTableLoad(load);
            }

            listeners.add(listener);

            if (choices) {
                listener(choices);
            }

            if (!isOpen && (!choices || choices.error)) {
                void load();
            }

            return () => {
                listeners.delete(listener);

                if (listeners.size === 0) {
                    unregister();
                    forget();
                }
            };
        },
        retry: () => {
            if (!isOpen) {
                void load();
            }
        },
    };
}

async function loadChoices({column, search, tableKey}: ChoicesRequestI): Promise<LinkChoicesI> {
    try {
        if (![column, tableKey].every((name) => typeof name === 'string' && name.trim() !== '')) {
            throw new Error(MISSING_NAMES_MESSAGE);
        }

        const answer = (await callServer({
            column,
            key: tableKey,
            limit: MAXIMUM_CHOICES,
            method: 'options',
            offset: 0,
            search,
        })) as {isTruncated: unknown; options: unknown} | null;

        const options: unknown = answer?.options;

        if (!Array.isArray(options) || !options.every(isLinkValue)) {
            throw new Error(UNREADABLE_ANSWER_MESSAGE);
        }

        return {error: null, isLoading: false, isTruncated: answer?.isTruncated === true, options};
    } catch (error) {
        return {error: error as Error, isLoading: false, isTruncated: false, options: []};
    }
}

function toLoadName({column, search, tableKey}: ChoicesRequestI) {
    return JSON.stringify([tableKey, column, search]);
}

function toRememberedLink(column: string, id: RowIdType, label: string) {
    return JSON.stringify([column, String(id), cutText(label, MAXIMUM_REMEMBERED_LABEL_LENGTH)]);
}
