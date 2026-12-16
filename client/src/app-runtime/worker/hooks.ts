import {useCallback, useEffect, useMemo, useRef, useState} from 'react';

import {callServer} from './calls';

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

const FIRST_POLL_DELAY = 1000;
const MAXIMUM_POLL_DELAY = 10_000;
const POLL_DELAY_FACTOR = 1.5;
const UNREADABLE_ANSWER_MESSAGE = 'The server sent an answer the app cannot read.';

let currentUser: AppUserI;

export function setUser(user: AppUserI) {
    currentUser = Object.freeze({...user});
}

export function useTable(key: string, options: TableOptionsI = {}) {
    const [state, setState] = useState<TableStateI>({error: null, isLoading: true, rows: [], total: 0});

    const latestRequestRef = useRef(0);
    const loadRef = useRef<(() => Promise<void>) | null>(null);

    const serializedOptions = JSON.stringify(options);

    const load = useCallback(async () => {
        const request = ++latestRequestRef.current;

        const updateState = (getNextState: (previousState: TableStateI) => TableStateI) => {
            if (request === latestRequestRef.current && loadRef.current === load) {
                setState(getNextState);
            }
        };

        try {
            const {rows, total} = await listRows(key, JSON.parse(serializedOptions));

            updateState(() => ({error: null, isLoading: false, rows, total}));
        } catch (error) {
            updateState((previousState) => ({...previousState, error: error as Error, isLoading: false}));
        }
    }, [key, serializedOptions]);

    const actions = useMemo(() => {
        const reload = async () => {
            await loadRef.current?.();
        };

        const reloadAfter = async (call: Promise<unknown>) => {
            const value = await call;

            await reload();

            return value;
        };

        return {
            insert: (values: Record<string, unknown>) => reloadAfter(callServer({key, method: 'insert', values})),
            reload,
            remove: (rowId: RowIdType) => reloadAfter(callServer({key, method: 'delete', rowId})),
            update: (rowId: RowIdType, values: Record<string, unknown>) =>
                reloadAfter(callServer({key, method: 'update', rowId, values})),
        };
    }, [key]);

    useEffect(() => {
        loadRef.current = load;

        void load();

        return () => {
            loadRef.current = null;
        };
    }, [load]);

    return {...state, ...actions};
}

export function useUser() {
    return currentUser;
}

export function useWorkflow(key: string) {
    const [state, setState] = useState<WorkflowStateI>({data: null, error: null, isRunning: false});

    const latestRequestRef = useRef(0);
    const abortControllerRef = useRef<AbortController | null>(null);

    const run = useCallback(
        async (input: Record<string, unknown> = {}) => {
            const request = ++latestRequestRef.current;
            const signal = abortControllerRef.current?.signal;

            const updateState = (getNextState: (previousState: WorkflowStateI) => WorkflowStateI) => {
                if (request === latestRequestRef.current && !signal?.aborted) {
                    setState(getNextState);
                }
            };

            updateState((previousState) => ({...previousState, error: null, isRunning: true}));

            try {
                const data = await runWorkflow(key, input, signal);

                updateState(() => ({data, error: null, isRunning: false}));

                return data;
            } catch (error) {
                updateState(() => ({data: null, error: error as Error, isRunning: false}));

                throw error;
            }
        },
        [key]
    );

    useEffect(() => {
        const abortController = new AbortController();

        abortControllerRef.current = abortController;

        return () => abortController.abort();
    }, []);

    return {...state, run};
}

async function listRows(key: string, options: TableOptionsI) {
    const page = (await callServer({key, method: 'list', query: toQuery(options)})) as {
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

        const timeoutId = setTimeout(resolve, delay);

        signal?.addEventListener('abort', () => clearTimeout(timeoutId), {once: true});
    });
}
