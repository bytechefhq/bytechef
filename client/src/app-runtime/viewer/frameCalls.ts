import type {CallRequestI} from '../worker/protocol';

type CheckType = (value: unknown) => boolean;

const FILTER_OPERATIONS = new Set([
    'CONTAINS_IGNORE_CASE',
    'EMPTY',
    'EQUALS',
    'GREATER',
    'GREATER_EQUALS',
    'LESS',
    'LESS_EQUALS',
    'NOT_EMPTY',
    'NOT_EQUALS',
]);

const MAXIMUM_NAME_LENGTH = 1000;

const SUMMARY_FUNCTIONS = new Set(['AVERAGE', 'COUNT', 'MAXIMUM', 'MINIMUM', 'SUM']);

const SUMMARY_UNITS = new Set(['DAY', 'MONTH', 'QUARTER', 'WEEK', 'YEAR']);

const MESSAGE_FIELDS = ['id', 'kind', 'method', 'version'];

export const isName = (value: unknown): value is string =>
    typeof value === 'string' && value.length > 0 && value.length <= MAXIMUM_NAME_LENGTH;

export const isRowId = (value: unknown): value is number | string =>
    (Number.isSafeInteger(value) && (value as number) >= 0) || (typeof value === 'string' && /^\d{1,38}$/.test(value));

const isCondition = createObjectCheck(
    {
        column: isName,
        operation: (value) => typeof value === 'string' && FILTER_OPERATIONS.has(value),
        value: () => true,
    },
    ['column', 'operation']
);

const isSort = createObjectCheck(
    {
        column: isName,
        direction: (value) => value === 'ASC' || value === 'DESC',
    },
    ['column', 'direction']
);

const isGroupColumn = createObjectCheck(
    {
        column: isName,
        unit: (value) => typeof value === 'string' && SUMMARY_UNITS.has(value),
    },
    ['column']
);

const isMeasure = createObjectCheck(
    {
        column: isName,
        function: (value) => typeof value === 'string' && SUMMARY_FUNCTIONS.has(value),
        name: isName,
    },
    ['function', 'name']
);

const isQuery = createObjectCheck({
    conditions: createListCheck(createListCheck(isCondition)),
    limit: Number.isSafeInteger,
    offset: Number.isSafeInteger,
    sorts: createListCheck(isSort),
});

const isSummaryQuery = createObjectCheck(
    {
        conditions: createListCheck(createListCheck(isCondition)),
        groupBy: createListCheck(isGroupColumn),
        limit: Number.isSafeInteger,
        measures: createListCheck(isMeasure),
        sorts: createListCheck(isSort),
        timeZone: isName,
    },
    ['measures']
);

const METHOD_FIELDS = new Map<string, Record<string, CheckType>>([
    ['delete', {key: isName, rowId: isRowId}],
    ['getRun', {runId: isName}],
    ['insert', {key: isName, values: isRecord}],
    ['list', {key: isName, query: isQuery}],
    [
        'options',
        {
            column: isName,
            key: isName,
            limit: Number.isSafeInteger,
            offset: Number.isSafeInteger,
            search: (value) => typeof value === 'string',
        },
    ],
    ['runWorkflow', {input: isRecord, key: isName}],
    ['summarize', {key: isName, query: isSummaryQuery}],
    ['update', {key: isName, rowId: isRowId, values: isRecord}],
]);

export function isRecord(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function toCallRequest(message: Record<string, unknown>): CallRequestI | undefined {
    const {method} = message;

    const fields = typeof method === 'string' ? METHOD_FIELDS.get(method) : undefined;

    if (!fields) {
        return undefined;
    }

    const names = Object.keys(fields);

    const hasUnknownField = Object.keys(message).some(
        (name) => !MESSAGE_FIELDS.includes(name) && !names.includes(name)
    );

    if (hasUnknownField || names.some((name) => !Object.hasOwn(message, name) || !fields[name](message[name]))) {
        return undefined;
    }

    return Object.fromEntries([['method', method], ...names.map((name) => [name, message[name]])]) as CallRequestI;
}

function createListCheck(isItem: CheckType): CheckType {
    return (value) => Array.isArray(value) && Array.from(value).every(isItem);
}

function createObjectCheck(fields: Record<string, CheckType>, requiredNames: string[] = []): CheckType {
    return (value) =>
        isRecord(value) &&
        requiredNames.every((name) => Object.hasOwn(value, name)) &&
        Object.keys(value).every((name) => Object.hasOwn(fields, name) && fields[name](value[name]));
}
