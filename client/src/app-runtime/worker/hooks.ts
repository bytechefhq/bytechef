import {useCallback, useEffect, useInsertionEffect, useMemo, useRef, useState} from 'react';

import {MAXIMUM_DOWNLOAD_ROWS} from '../shared/download';
import {callServer} from './calls';
import {reportError} from './errors';
import {getAcknowledgedSequence} from './operationQueue';
import {refreshAfterWrite, registerTableLoad} from './tableWrites';

import type {ConditionI, FilterOperationType, RowIdType, TableQueryI} from './protocol';
import type {AppUserI} from './workerSource';

export type RowType = {id: RowIdType} & Record<string, unknown>;

export interface TableOptionsI {
    filter?: Record<string, unknown>;
    limit?: number;
    offset?: number;
    sort?: {column: string; direction?: 'asc' | 'desc'};
}

interface TableStateI {
    error: Error | null;
    isLoading: boolean;
    rows: RowType[];
    total: number;
}

interface WorkflowRunI {
    errorMessage: string | null;
    result: unknown;
    runId: string;
    status: string;
}

interface WorkflowStateI {
    data: unknown;
    error: Error | null;
    isRunning: boolean;
}

const FILTER_OPERATIONS: Record<string, FilterOperationType> = {
    contains: 'CONTAINS_IGNORE_CASE',
    gt: 'GREATER',
    gte: 'GREATER_EQUALS',
    lt: 'LESS',
    lte: 'LESS_EQUALS',
    ne: 'NOT_EQUALS',
};

const ALL_ROWS_PAGE_SIZE = 200;
const FIRST_POLL_DELAY = 1000;
const INITIAL_TABLE_STATE: TableStateI = {error: null, isLoading: true, rows: [], total: 0};
const INITIAL_WORKFLOW_STATE: WorkflowStateI = {data: null, error: null, isRunning: false};
const MAXIMUM_POLL_DELAY = 10_000;
const MAXIMUM_QUICK_RELOADS = 10;
const POLL_DELAY_FACTOR = 1.5;
const QUICK_RELOAD_TIME = 1000;
const SLOW_RELOAD_INTERVAL = 2000;
const TOO_MANY_ROWS_MESSAGE = 'The table has more than 5,000 matching rows. Narrow the filter.';
const UNREADABLE_ANSWER_MESSAGE = 'The server sent an answer the app cannot read.';

let currentUser: AppUserI;

export function setUser(user: AppUserI) {
    currentUser = Object.freeze({...user});
}

export function useTable(key: string, options: TableOptionsI = {}) {
    const [keyedState, setKeyedState] = useState({key, state: INITIAL_TABLE_STATE});

    const lastLoadRef = useRef({quickReloads: 0, selection: '', sequence: 0, startedAt: -Infinity});
    const latestRequestRef = useRef(0);
    const loadRef = useRef<(() => Promise<void>) | null>(null);

    const selection = JSON.stringify([key, {...options, limit: undefined, offset: undefined}]);
    const serializedOptions = JSON.stringify(options);

    const load = useCallback(async () => {
        const request = ++latestRequestRef.current;

        lastLoadRef.current.startedAt = performance.now();

        const updateState = (getNextState: (previousState: TableStateI) => TableStateI) => {
            if (request === latestRequestRef.current) {
                setKeyedState((previous) => ({
                    key,
                    state: getNextState(previous.key === key ? previous.state : INITIAL_TABLE_STATE),
                }));
            }
        };

        try {
            const {rows, total} = await listRows(key, toQuery(JSON.parse(serializedOptions)));

            updateState(() => ({error: null, isLoading: false, rows, total}));
        } catch (error) {
            updateState((previousState) => ({...previousState, error: error as Error, isLoading: false}));
        }
    }, [key, serializedOptions]);

    const loadAll = useCallback(() => listAllRows(key, JSON.parse(serializedOptions)), [key, serializedOptions]);

    const reload = useCallback(async () => {
        await loadRef.current?.();
    }, []);

    const actions = useMemo(
        () => ({
            insert: (values: Record<string, unknown>) =>
                refreshAfterWrite(key, callServer({key, method: 'insert', values})),
            reload,
            remove: (rowId: RowIdType) => refreshAfterWrite(key, callServer({key, method: 'delete', rowId})),
            update: (rowId: RowIdType, values: Record<string, unknown>) =>
                refreshAfterWrite(key, callServer({key, method: 'update', rowId, values})),
        }),
        [key, reload]
    );

    useEffect(() => registerTableLoad(key, reload), [key, reload]);

    useEffect(() => {
        const lastLoad = lastLoadRef.current;

        const sequence = getAcknowledgedSequence();
        const passedTime = performance.now() - lastLoad.startedAt;

        const isSlowedDown = lastLoad.quickReloads > MAXIMUM_QUICK_RELOADS;

        const isQuickReload =
            selection !== lastLoad.selection &&
            sequence === lastLoad.sequence &&
            passedTime < (isSlowedDown ? SLOW_RELOAD_INTERVAL : QUICK_RELOAD_TIME);

        lastLoad.quickReloads = isQuickReload ? lastLoad.quickReloads + 1 : 0;
        lastLoad.selection = selection;
        lastLoad.sequence = sequence;

        loadRef.current = load;

        let timeoutId: ReturnType<typeof setTimeout> | undefined;

        if (lastLoad.quickReloads > MAXIMUM_QUICK_RELOADS) {
            reportError(
                new Error(
                    `useTable('${key}') gets different options on every render, so it loads its rows again and again. ` +
                        'Keep values such as new Date() in state or useMemo.'
                ),
                'render'
            );

            timeoutId = setTimeout(() => void load(), SLOW_RELOAD_INTERVAL - passedTime);
        } else {
            void load();
        }

        return () => {
            clearTimeout(timeoutId);

            loadRef.current = null;
        };
    }, [key, load, selection]);

    return {...(keyedState.key === key ? keyedState.state : INITIAL_TABLE_STATE), ...actions, loadAll};
}

export function useUser() {
    return currentUser;
}

export function useWorkflow(key: string) {
    const [keyedState, setKeyedState] = useState({key, state: INITIAL_WORKFLOW_STATE});

    const abortControllerRef = useRef<AbortController | null>(null);
    const latestRequestRef = useRef(0);

    const run = useCallback(
        async (input?: unknown) => {
            const request = ++latestRequestRef.current;
            const signal = abortControllerRef.current?.signal;

            const updateState = (getNextState: (previousState: WorkflowStateI) => WorkflowStateI) => {
                if (request === latestRequestRef.current && !signal?.aborted) {
                    setKeyedState((previous) => ({
                        key,
                        state: getNextState(previous.key === key ? previous.state : INITIAL_WORKFLOW_STATE),
                    }));
                }
            };

            updateState((previousState) => ({...previousState, error: null, isRunning: true}));

            try {
                const data = await runWorkflow(key, toInput(input), signal);

                updateState(() => ({data, error: null, isRunning: false}));

                return data;
            } catch (error) {
                updateState(() => ({data: null, error: error as Error, isRunning: false}));

                throw error;
            }
        },
        [key]
    );

    useInsertionEffect(() => {
        const abortController = new AbortController();

        abortControllerRef.current = abortController;

        return () => abortController.abort();
    }, []);

    return {...(keyedState.key === key ? keyedState.state : INITIAL_WORKFLOW_STATE), run};
}

async function listAllRows(key: string, {filter, sort}: TableOptionsI) {
    const query = toQuery({filter, limit: ALL_ROWS_PAGE_SIZE, sort: {column: 'id'}});

    const [conditions = []] = query.conditions || [];
    const rows: RowType[] = [];

    let page = await listRows(key, query);

    while (true) {
        rows.push(...page.rows);

        if (page.total > MAXIMUM_DOWNLOAD_ROWS || rows.length > MAXIMUM_DOWNLOAD_ROWS) {
            throw new Error(TOO_MANY_ROWS_MESSAGE);
        }

        const lastRow = page.rows.at(-1);

        if (!lastRow || page.rows.length < ALL_ROWS_PAGE_SIZE) {
            return sort ? sortRows(rows, sort) : rows;
        }

        page = await listRows(key, {
            ...query,
            conditions: [[...conditions, {column: 'id', operation: 'GREATER', value: lastRow.id}]],
        });
    }
}

async function listRows(key: string, query: TableQueryI) {
    const page = (await callServer({key, method: 'list', query})) as {
        rows: RowType[];
        total: number;
    } | null;

    if (!Array.isArray(page?.rows) || typeof page.total !== 'number') {
        throw new Error(UNREADABLE_ANSWER_MESSAGE);
    }

    return page;
}

async function runWorkflow(key: string, input: Record<string, unknown>, signal?: AbortSignal) {
    let run = toRun(await callServer({input, key, method: 'runWorkflow'}));
    let delay = FIRST_POLL_DELAY;

    while (run.status === 'RUNNING') {
        await wait(delay, signal);

        run = toRun(await callServer({method: 'getRun', runId: run.runId}));
        delay = Math.min(delay * POLL_DELAY_FACTOR, MAXIMUM_POLL_DELAY);
    }

    switch (run.status) {
        case 'APPROVAL_REQUIRED':
            return {runId: run.runId, status: 'WAITING'};
        case 'CANCELLED':
            throw new Error(run.errorMessage || 'The workflow was cancelled.');
        case 'COMPLETED':
            return run.result;
        case 'FAILED':
            throw new Error(run.errorMessage || 'The workflow failed.');
        default:
            throw new Error(UNREADABLE_ANSWER_MESSAGE);
    }
}

function isWithoutValue(value: unknown) {
    return value === undefined || value === null || (typeof value === 'string' && value.trim() === '');
}

function sortRows(rows: RowType[], {column, direction}: {column: string; direction?: 'asc' | 'desc'}) {
    const isNumberColumn = rows.some((row) => typeof row[column] === 'number');
    const sign = direction === 'desc' ? -1 : 1;

    return rows.sort((firstRow, secondRow) => {
        const firstValue = firstRow[column] ?? null;
        const secondValue = secondRow[column] ?? null;

        if (firstValue === null || secondValue === null) {
            return Number(firstValue === null) - Number(secondValue === null);
        }

        return (
            sign *
            (isNumberColumn
                ? Number(firstValue) - Number(secondValue)
                : String(firstValue).localeCompare(String(secondValue)))
        );
    });
}

function toConditions(column: string, test: unknown): ConditionI[] {
    if (typeof test !== 'object' || test === null) {
        return [isWithoutValue(test) ? {column, operation: 'EMPTY'} : {column, operation: 'EQUALS', value: test}];
    }

    return Object.entries(test).flatMap(([name, value]): ConditionI[] => {
        if (!Object.hasOwn(FILTER_OPERATIONS, name)) {
            throw new Error(`Unknown filter operation '${name}' for the column '${column}'.`);
        }

        if (isWithoutValue(value)) {
            return name === 'ne' ? [{column, operation: 'NOT_EMPTY'}] : [];
        }

        return [{column, operation: FILTER_OPERATIONS[name], value}];
    });
}

function toInput(input: unknown) {
    const isEvent = typeof (input as {preventDefault?: unknown} | null | undefined)?.preventDefault === 'function';

    return input === undefined || isEvent ? {} : (input as Record<string, unknown>);
}

function toQuery({filter, limit, offset, sort}: TableOptionsI) {
    const query: TableQueryI = {};

    const conditions = Object.entries(filter || {}).flatMap(([column, test]) => toConditions(column, test));

    if (conditions.length > 0) {
        query.conditions = [conditions];
    }

    if (sort) {
        query.sorts = [{column: sort.column, direction: sort.direction === 'desc' ? 'DESC' : 'ASC'}];
    }

    if (typeof limit === 'number') {
        query.limit = limit;
    }

    if (typeof offset === 'number') {
        query.offset = offset;
    }

    return query;
}

function toRun(value: unknown) {
    const run = value as WorkflowRunI | null;

    if (typeof run?.status !== 'string' || typeof run.runId !== 'string') {
        throw new Error(UNREADABLE_ANSWER_MESSAGE);
    }

    return run;
}

function wait(delay: number, signal?: AbortSignal) {
    return new Promise<void>((resolve) => {
        if (signal?.aborted) {
            return;
        }

        const stopWaiting = () => clearTimeout(timeoutId);

        const timeoutId = setTimeout(() => {
            signal?.removeEventListener('abort', stopWaiting);

            resolve();
        }, delay);

        signal?.addEventListener('abort', stopWaiting);
    });
}
