import {useCallback, useInsertionEffect, useMemo, useRef, useState} from 'react';

import {MAXIMUM_DOWNLOAD_ROWS} from '../shared/download';
import {callServer} from './calls';
import {toConditions} from './conditions';
import {UNREADABLE_ANSWER_MESSAGE} from './errors';
import {checkFileFields} from './files';
import {toLabel, toSentValues} from './links';
import {forgetSavedUploads, rememberSavedUploads, replaceSavedUploads, sendAfterUploads} from './savedUploads';
import {
    type SummaryGroupType,
    type SummaryOptionsI,
    TIME_ZONE,
    loadSummary,
    refuseFunction,
    rememberPartialRows,
} from './summaries';
import {refreshAfterWrite} from './tableWrites';
import {checkTableName, readOptions, serialize, toTableName, useServerData} from './useServerData';

import type {CallRequestI, RowIdType, TableQueryI} from './protocol';
import type {AppUserI} from './workerSource';

export type RowType = {id: RowIdType} & Record<string, unknown>;

export interface TableOptionsI {
    filter?: Record<string, unknown>;
    limit?: number;
    offset?: number;
    sort?: {column: string; direction?: 'asc' | 'desc'};
}

interface SummaryStateI {
    error: Error | null;
    groups: SummaryGroupType[];
    isLoading: boolean;
    isTruncated: boolean;
    timeZone: string;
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

const ALL_ROWS_PAGE_SIZE = 200;
const FIRST_POLL_DELAY = 1000;
const INITIAL_SUMMARY_STATE: SummaryStateI = {
    error: null,
    groups: [],
    isLoading: true,
    isTruncated: false,
    timeZone: TIME_ZONE,
};
const INITIAL_TABLE_STATE: TableStateI = {error: null, isLoading: true, rows: [], total: 0};
const INITIAL_WORKFLOW_STATE: WorkflowStateI = {data: null, error: null, isRunning: false};
const MAXIMUM_POLL_DELAY = 10_000;
const NOT_ALL_ROWS_NOTE = 'Not all rows are shown';
const POLL_DELAY_FACTOR = 1.5;
const TOO_MANY_ROWS_MESSAGE = 'The table has more than 5,000 matching rows. Narrow the filter.';

let currentUser: AppUserI;

export function setUser(user: AppUserI) {
    currentUser = Object.freeze({...user});
}

export function useSummary(key: string, options: SummaryOptionsI) {
    const {reload, state} = useServerData({
        hookName: 'useSummary',
        initialState: INITIAL_SUMMARY_STATE,
        isOneAtATime: true,
        key: toTableName(key),
        load: loadSummary,
        options: options || {},
        replacer: refuseFunction,
    });

    return {...state, reload};
}

export function useTable(key: string, options: TableOptionsI = {}) {
    const tableName = toTableName(key);

    const {reload, state} = useServerData({
        hookName: 'useTable',
        initialState: INITIAL_TABLE_STATE,
        key: tableName,
        load: loadRows,
        options,
    });

    const serializedOptions = serialize(options);

    const loadAll = useCallback(async () => {
        checkTableName('useTable', tableName);

        return await listAllRows(tableName, readOptions('useTable', tableName, serializedOptions));
    }, [serializedOptions, tableName]);

    const actions = useMemo(
        () => ({
            insert: (values: Record<string, unknown>) =>
                writeRow(tableName, {method: 'insert', values: toSentValues(values)}),
            reload,
            remove: (rowId: RowIdType) => writeRow(tableName, {method: 'delete', rowId}),
            update: (rowId: RowIdType, values: Record<string, unknown>) =>
                writeRow(tableName, {method: 'update', rowId, values: toSentValues(values)}),
        }),
        [reload, tableName]
    );

    return {...state, ...actions, loadAll};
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

async function loadRows(key: string, options: TableOptionsI) {
    const {rows, total} = await listRows(key, toQuery(options));

    if (total > rows.length) {
        rememberPartialRows(rows, NOT_ALL_ROWS_NOTE);
    }

    return {rows, total};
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

async function sendWrite(request: CallRequestI & {key: string}) {
    const answer = await callServer(replaceSavedUploads(request));

    if (request.method === 'delete' && request.rowId !== undefined) {
        forgetSavedUploads(request.key, request.rowId);
    } else {
        rememberSavedUploads(request, answer);
    }

    return answer;
}

function sortRows(rows: RowType[], {column, direction}: {column: string; direction?: 'asc' | 'desc'}) {
    const isNumberColumn = rows.some((row) => typeof row[column] === 'number');
    const sign = direction === 'desc' ? -1 : 1;

    return rows.sort((firstRow, secondRow) => {
        const firstValue = toLabel(firstRow[column]) ?? null;
        const secondValue = toLabel(secondRow[column]) ?? null;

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

function toInput(input: unknown) {
    const isEvent = typeof (input as {preventDefault?: unknown} | null | undefined)?.preventDefault === 'function';

    return input === undefined || isEvent ? {} : (input as Record<string, unknown>);
}

function toQuery({filter, limit, offset, sort}: TableOptionsI) {
    const query: TableQueryI = toConditions(filter);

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

async function writeRow(key: string, request: Omit<CallRequestI, 'key'>) {
    checkTableName('useTable', key);
    checkFileFields(key, request.method, request.values);

    const keyedRequest = {...request, key};

    return await refreshAfterWrite(
        key,
        sendAfterUploads(keyedRequest, () => sendWrite(keyedRequest))
    );
}
