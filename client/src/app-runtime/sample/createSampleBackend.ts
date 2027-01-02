import {STOPPED_MESSAGE} from '../viewer/callQueue';
import {checkFields, readObject, readOptions, readQuery, readRowId, readSummaryQuery, readText} from './callReader';
import {coerceValue, compareCells, isBlank, isStorableCell, toJsonValue} from './columnValues';
import {toJsonNumber} from './decimals';
import {type ResolvedFilterI, createRowCheck} from './rowConditions';
import {type RowSummaryI, checkNames, checkTypes, summarizeRows} from './rowSummary';
import {createSampleAnswer} from './sampleAnswer';
import {createInvalidRequestError, createNotAvailableError, createSampleError, toShownName} from './sampleErrors';
import {
    type StoredRowI,
    type StoredTableI,
    createServerSetCell,
    createStoredTables,
    getCell,
    toColumnKey,
    toUserCell,
} from './storedTables';

import type {CallRequestI} from '../worker/protocol';
import type {SampleFilterI, SampleSortI} from './callReader';
import type {
    SampleCellType,
    SampleColumnTypeType,
    SampleOperationType,
    SampleRowI,
    SampleTableI,
    SampleUserI,
    SampleWorkflowI,
} from './sampleTypes';

export interface SampleBackendOptionsI {
    appId: number;
    now?: () => Date;
    rows?: Record<string, SampleRowI[]>;
    tables: SampleTableI[];
    user: SampleUserI;
    workflowDelay?: number;
    workflows: SampleWorkflowI[];
}

export interface SampleBackendI {
    sendCall: (call: CallRequestI, signal?: AbortSignal) => Promise<unknown>;
}

interface BoundTableI {
    columns: Map<string, string>;
    linkColumns: Map<string, {columns: [string, SampleColumnTypeType][]; labelColumn?: string}>;
    storedTable: StoredTableI;
    table: SampleTableI;
    writableColumns: Map<string, string>;
}

type JsonObjectType = Record<string, unknown>;

const DEFAULT_WORKFLOW_DELAY = 600;
const ID_COLUMN = 'id';
const LINKED_ROW_ID_PATTERN = /^[1-9]\d{0,18}$/;
const MAXIMUM_BODY_BYTES = 1_048_576;
const MAXIMUM_LIMIT = 200;
const MAXIMUM_LONG = 9_223_372_036_854_775_807n;
const MAXIMUM_OPTIONS_LIMIT = 50;
const MAXIMUM_OPTIONS_OFFSET = 10_000;
const MAXIMUM_ROWS = 5000;
const MAXIMUM_RUNS = 100;
const MAXIMUM_SEARCH_LENGTH = 200;
const MAXIMUM_STORED_LENGTH = 2_000_000;
const MAXIMUM_UPLOAD_ID_LENGTH = 64;
const UTC = 'UTC';

const METHOD_FIELDS = new Map([
    ['delete', ['key', 'rowId']],
    ['getRun', ['runId']],
    ['insert', ['key', 'values']],
    ['list', ['key', 'query']],
    ['options', ['column', 'key', 'limit', 'offset', 'search']],
    ['runWorkflow', ['input', 'key']],
    ['summarize', ['key', 'query']],
    ['update', ['key', 'rowId', 'values']],
]);

export function createSampleBackend({
    appId,
    now = () => new Date(),
    rows,
    tables,
    user,
    workflowDelay = DEFAULT_WORKFLOW_DELAY,
    workflows,
}: SampleBackendOptionsI): SampleBackendI {
    const startTime = now().getTime();

    const storedTables = createStoredTables({appId, now: startTime, rows, tables, userId: user.id});

    const boundTables = new Map(tables.map((table) => [table.key, bindTable(table, storedTables)]));
    const runs = new Map<string, SampleWorkflowI>();
    const workflowsByKey = new Map(workflows.map((workflow) => [workflow.key, workflow]));

    let runCount = 0;

    const answerCall = async (call: JsonObjectType, signal?: AbortSignal) => {
        const method = typeof call.method === 'string' ? call.method : '';

        const fields = METHOD_FIELDS.get(method);

        if (!fields) {
            throw createNotAvailableError();
        }

        checkFields(call, ['method', ...fields]);

        switch (method) {
            case 'delete':
                return deleteRow(readText(call, 'key'), readRowId(call.rowId));
            case 'getRun':
                return getRun(readText(call, 'runId'));
            case 'insert':
                return insertRow(readText(call, 'key'), readObject(call.values, 'values'));
            case 'list':
                return listRows(readText(call, 'key'), readQuery(call.query));
            case 'options':
                return listOptions(readText(call, 'key'), readOptions(call));
            case 'runWorkflow':
                if (call.input !== undefined) {
                    readObject(call.input, 'input');
                }

                return await runWorkflow(readText(call, 'key'), signal);
            case 'summarize':
                return summarize(readText(call, 'key'), readSummaryQuery(call.query));
            default:
                return updateRow(readText(call, 'key'), readRowId(call.rowId), readObject(call.values, 'values'));
        }
    };

    const checkStorage = (addedLength: number) => {
        let storedLength = addedLength;

        for (const storedTable of storedTables.values()) {
            for (const {size} of storedTable.rows) {
                storedLength += size;
            }
        }

        if (storedLength > MAXIMUM_STORED_LENGTH) {
            throw createStorageError();
        }
    };

    const deleteRow = (key: string, rowId: bigint) => {
        const boundTable = getAllowedTable(key, 'DELETE');

        const {storedTable} = boundTable;

        const row = findRow(boundTable, rowId);

        for (const linkingTable of storedTables.values()) {
            const linkKeys = [...linkingTable.columns]
                .filter(([, {linkedTable}]) => linkedTable === storedTable)
                .map(([columnKey]) => columnKey);

            const isUsed = linkingTable.rows.some(
                (linkingRow) =>
                    linkingRow !== row && linkKeys.some((linkKey) => linkingRow.values.get(linkKey) === rowId)
            );

            if (isUsed) {
                throw createSampleError(
                    'This row is still used by other data and cannot be deleted.',
                    'APP_DATA_TABLE_ROW_IN_USE'
                );
            }
        }

        storedTable.rows = storedTable.rows.filter((storedRow) => storedRow !== row);

        return {};
    };

    const findRow = (boundTable: BoundTableI, rowId: bigint) => {
        const ownRows = listOwnRows(boundTable);

        const foundRow = ownRows.find(({id}) => id === rowId);

        if (!foundRow) {
            throw createSampleError(
                `No row ${rowId} in the data table '${boundTable.table.key}'`,
                'APP_DATA_TABLE_ROW_NOT_FOUND'
            );
        }

        return foundRow;
    };

    const getAllowedTable = (key: string, operation: SampleOperationType) => {
        const boundTable = getBoundTable(key);

        if (!boundTable.table.operations.includes(operation)) {
            throw createSampleError(
                `The app may not use the operation ${operation} on the data table '${toShownName(key)}'`,
                'APP_OPERATION_NOT_ALLOWED'
            );
        }

        return boundTable;
    };

    const getBoundTable = (key: string) => {
        const shownKey = toShownName(key);

        const boundTable = boundTables.get(shownKey);

        if (!boundTable) {
            throw createSampleError(
                `No data table is bound to the app under '${shownKey}'`,
                'APP_DATA_TABLE_NOT_FOUND'
            );
        }

        return boundTable;
    };

    const getRun = (runId: string) => {
        const workflow = runs.get(runId);

        if (!workflow) {
            throw createSampleError(`No workflow run '${runId}' of this app`, 'APP_WORKFLOW_RUN_NOT_FOUND');
        }

        return toRun(runId, workflow);
    };

    const insertRow = (key: string, sentValues: JsonObjectType) => {
        const boundTable = getAllowedTable(key, 'CREATE');

        const {
            storedTable,
            table: {ownerColumn, serverSetColumns},
        } = boundTable;

        const values = coerceValues(boundTable, toWritableValues(boundTable, sentValues), false);

        for (const columnKey of (serverSetColumns || []).map(toColumnKey)) {
            if (storedTable.columns.has(columnKey)) {
                values.set(
                    columnKey,
                    createServerSetCell(storedTable, columnKey, {appId, now: now().getTime(), userId: user.id})
                );
            }
        }

        if (ownerColumn) {
            const ownerKey = toColumnKey(ownerColumn);

            values.set(ownerKey, toUserCell(storedTable, ownerKey, user.id));
        }

        checkLinkedRows(storedTable, values);

        const size = measureValues(values);

        if (storedTable.rows.length >= MAXIMUM_ROWS) {
            throw createStorageError();
        }

        checkStorage(size);

        const row: StoredRowI = {id: storedTable.nextId++, size, values};

        storedTable.rows.push(row);

        return toJsonRow(boundTable, row);
    };

    const listOptions = (key: string, {column, limit, offset, search}: ReturnType<typeof readOptions>) => {
        const {columns, linkColumns, storedTable, table, writableColumns} = getBoundTable(key);

        const link = columns.get(toColumnKey(column)) === column ? linkColumns.get(toColumnKey(column)) : undefined;

        if (!link) {
            throw createInvalidRequestError(`'${resolveColumn(columns, column)}' is not a link`);
        }

        const isWriting = table.operations.includes('CREATE') || table.operations.includes('UPDATE');

        if (!isWriting || writableColumns.get(toColumnKey(column)) !== column) {
            throw createSampleError(
                `The app may not choose rows for '${column}' of the data table '${toShownName(key)}'`,
                'APP_OPERATION_NOT_ALLOWED'
            );
        }

        checkOptions(limit, offset, search);

        const {labelColumn} = link;

        const isSearching = search !== undefined && !isBlank(search);

        if (isSearching && !labelColumn) {
            throw createSampleError('This list cannot be searched.', 'APP_DATA_TABLE_UNAVAILABLE');
        }

        const linkedRows = storedTable.columns.get(toColumnKey(column))?.linkedTable?.rows || [];

        const foundRows = linkedRows.filter(
            createRowCheck(
                isSearching && labelColumn
                    ? [[{column: labelColumn, operation: 'CONTAINS_IGNORE_CASE', type: 'STRING', value: search}]]
                    : []
            )
        );

        if (labelColumn) {
            const labelKey = toColumnKey(labelColumn);

            foundRows.sort(createRowOrder([{column: labelColumn, direction: 'ASC'}]));

            foundRows.sort((first, second) => Number(!getCell(first, labelKey)) - Number(!getCell(second, labelKey)));
        }

        return {
            isTruncated: foundRows.length > offset + limit,
            options: foundRows.slice(offset, offset + limit).map((row) => toLinkValue(link, row)),
        };
    };

    const listOwnRows = ({storedTable, table: {ownerColumn}}: BoundTableI) => {
        if (!ownerColumn) {
            return storedTable.rows;
        }

        const ownerKey = toColumnKey(ownerColumn);

        const ownerCell = toUserCell(storedTable, ownerKey, user.id);

        return storedTable.rows.filter((row) => {
            const cell = getCell(row, ownerKey);

            return cell !== null && compareCells(cell, ownerCell) === 0;
        });
    };

    const listRows = (key: string, {conditions, limit, offset, sorts}: ReturnType<typeof readQuery>) => {
        const boundTable = getAllowedTable(key, 'READ');

        if (limit < 1 || limit > MAXIMUM_LIMIT) {
            throw createInvalidRequestError(`limit must be between 1 and ${MAXIMUM_LIMIT}`);
        }

        if (offset < 0) {
            throw createInvalidRequestError('offset must not be negative');
        }

        const filters = resolveFilters(boundTable, conditions);
        const resolvedSorts = resolveSorts(boundTable, sorts);

        const isMatching = createRowCheck(filters);

        checkFileSorts(boundTable, resolvedSorts);

        const foundRows = listOwnRows(boundTable).filter(isMatching).sort(createRowOrder(resolvedSorts));

        return {
            rows: foundRows.slice(offset, offset + limit).map((row) => toJsonRow(boundTable, row)),
            total: foundRows.length,
        };
    };

    const runWorkflow = async (key: string, signal?: AbortSignal) => {
        const shownKey = toShownName(key);

        const workflow = workflowsByKey.get(shownKey);

        if (!workflow) {
            throw createSampleError(`No workflow is bound to the app under '${shownKey}'`, 'APP_WORKFLOW_NOT_FOUND');
        }

        await waitUnlessStopped(workflowDelay, signal);

        const runId = `sample-${++runCount}`;

        runs.set(runId, workflow);

        if (runs.size > MAXIMUM_RUNS) {
            const [oldestRunId] = runs.keys();

            runs.delete(oldestRunId);
        }

        return toRun(runId, workflow);
    };

    const summarize = (key: string, query: ReturnType<typeof readSummaryQuery>) => {
        const boundTable = getAllowedTable(key, 'READ');

        const filters = resolveFilters(boundTable, query.conditions);

        const summary = resolveSummary(boundTable, query);

        checkNames(summary);
        checkLabelColumns(boundTable, summary);
        checkTypes(summary);

        const isMatching = createRowCheck(filters);

        return summarizeRows(
            listOwnRows(boundTable).filter(isMatching),
            summary,
            isKnownTimeZone(query.timeZone) ? query.timeZone : UTC
        );
    };

    const toRun = (runId: string, {key, outputSchema}: SampleWorkflowI) => ({
        errorMessage: null,
        result: createSampleAnswer(outputSchema, {now: startTime, seed: `${appId} ${key}`}),
        runId,
        status: 'COMPLETED',
        workflowKey: key,
    });

    const updateRow = (key: string, rowId: bigint, sentValues: JsonObjectType) => {
        const boundTable = getAllowedTable(key, 'UPDATE');

        const writableValues = toWritableValues(boundTable, sentValues);

        const row = findRow(boundTable, rowId);

        const values = coerceValues(boundTable, writableValues, true);

        checkLinkedRows(boundTable.storedTable, values);

        const nextValues = new Map([...row.values, ...values]);

        const size = measureValues(nextValues);

        if (size > row.size) {
            checkStorage(size - row.size);
        }

        row.size = size;
        row.values = nextValues;

        return toJsonRow(boundTable, row);
    };

    return {
        sendCall: async (call, signal) => {
            const body = JSON.stringify(call);

            if (new TextEncoder().encode(body).length > MAXIMUM_BODY_BYTES) {
                throw new Error('A call can send at most 1 MB.');
            }

            return await answerCall(JSON.parse(body) as JsonObjectType, signal);
        },
    };
}

function bindTable(table: SampleTableI, storedTables: Map<string, StoredTableI>): BoundTableI {
    const links = Object.entries(table.links || {});

    const columnNames = new Set([...Object.keys(table.columns), ...links.map(([columnName]) => columnName)]);

    return {
        columns: toColumnNames(columnNames),
        linkColumns: new Map(
            links.map(([columnName, {columns, labelColumn}]) => [
                toColumnKey(columnName),
                {columns: Object.entries(columns || {}), labelColumn: labelColumn || undefined},
            ])
        ),
        storedTable: storedTables.get(toColumnKey(table.tableName))!,
        table,
        writableColumns: toColumnNames(table.writableColumns || []),
    };
}

function checkFileSorts({storedTable}: BoundTableI, sorts: SampleSortI[]) {
    for (const {column} of sorts) {
        if (getColumnType(storedTable, column) === 'FILE') {
            throw createInvalidRequestError(`Column '${column}' holds files and cannot be sorted`);
        }
    }
}

function checkLabelColumns({linkColumns, table}: BoundTableI, {groupColumns}: RowSummaryI) {
    for (const {column, type} of groupColumns) {
        if (type === 'LINK' && !linkColumns.get(toColumnKey(column))?.labelColumn) {
            throw createSampleError(
                `The data table bound under '${table.key}' no longer fits its binding`,
                'APP_DATA_TABLE_UNAVAILABLE'
            );
        }
    }
}

function checkLinkedRows({columns}: StoredTableI, values: Map<string, SampleCellType>) {
    for (const [columnKey, cell] of values) {
        const column = columns.get(columnKey);

        if (column?.type === 'LINK' && cell !== null && !column.linkedTable?.rows.some(({id}) => id === cell)) {
            throw createSampleError('The chosen entry no longer exists.', 'APP_DATA_TABLE_LINKED_ROW_NOT_FOUND');
        }
    }
}

function checkOptions(limit: number, offset: number, search: string | undefined) {
    if (limit < 1 || limit > MAXIMUM_OPTIONS_LIMIT) {
        throw createInvalidRequestError(`limit must be between 1 and ${MAXIMUM_OPTIONS_LIMIT}`);
    }

    if (offset < 0) {
        throw createInvalidRequestError('offset must not be negative');
    }

    if (offset > MAXIMUM_OPTIONS_OFFSET) {
        throw createInvalidRequestError(`offset must be at most ${MAXIMUM_OPTIONS_OFFSET}`);
    }

    if (search !== undefined && search.length > MAXIMUM_SEARCH_LENGTH) {
        throw createInvalidRequestError(`search must have at most ${MAXIMUM_SEARCH_LENGTH} characters`);
    }

    if (search !== undefined && (search.includes('\0') || /\p{Surrogate}/u.test(search))) {
        throw createInvalidRequestError('The search is not valid text');
    }
}

function coerceValues(
    {storedTable}: BoundTableI,
    writableValues: Map<string, unknown>,
    isUpdate: boolean
): Map<string, SampleCellType> {
    const values = new Map<string, SampleCellType>();

    for (const [columnName, value] of writableValues) {
        const columnKey = toColumnKey(columnName);

        const column = storedTable.columns.get(columnKey);

        if (column?.type === 'FILE') {
            checkFileValue(columnName, value, isUpdate);
        }

        if (column) {
            values.set(columnKey, coerceValue({name: columnName, type: column.type}, value, true));
        }
    }

    if (!Array.from(values.values()).every(isStorableCell)) {
        throw createInvalidRequestError('The data table cannot hold a value that was sent');
    }

    return values;
}

function checkFileValue(columnName: string, value: unknown, isUpdate: boolean) {
    if (value === null) {
        return;
    }

    if (isUploadValue(value)) {
        throw createNotAvailableError();
    }

    throw createInvalidRequestError(
        isUpdate
            ? `Column '${columnName}' accepts only an uploaded file, the file it already has, or nothing`
            : `Column '${columnName}' accepts only an uploaded file or nothing`
    );
}

function createRowOrder(sorts: SampleSortI[]) {
    const sortKeys = sorts.map(({column, direction}) => ({
        columnKey: toColumnKey(column),
        sign: direction === 'DESC' ? -1 : 1,
    }));

    return (first: StoredRowI, second: StoredRowI) => {
        for (const {columnKey, sign} of sortKeys) {
            const firstCell = getCell(first, columnKey);
            const secondCell = getCell(second, columnKey);

            const order =
                firstCell === null || secondCell === null
                    ? Number(firstCell === null) - Number(secondCell === null)
                    : sign * compareCells(firstCell, secondCell);

            if (order !== 0) {
                return order;
            }
        }

        return compareCells(first.id, second.id);
    };
}

function createStorageError() {
    return createSampleError('The data table storage limit is reached', 'APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED');
}

function getColumnType({columns}: StoredTableI, columnName: string): SampleColumnTypeType {
    return columnName === ID_COLUMN ? 'INTEGER' : columns.get(toColumnKey(columnName))!.type;
}

function isKnownTimeZone(timeZone: string | undefined): timeZone is string {
    if (!timeZone || /^[+-]/.test(timeZone)) {
        return false;
    }

    try {
        const {timeZone: knownTimeZone} = new Intl.DateTimeFormat('en-US', {timeZone}).resolvedOptions();

        return knownTimeZone === timeZone || knownTimeZone.toLowerCase() !== timeZone.toLowerCase();
    } catch {
        return false;
    }
}

function isUploadValue(value: unknown) {
    if (typeof value !== 'object' || value === null || Object.keys(value).length !== 1) {
        return false;
    }

    return (
        'uploadId' in value && typeof value.uploadId === 'string' && value.uploadId.length <= MAXIMUM_UPLOAD_ID_LENGTH
    );
}

function measureValues(values: Map<string, SampleCellType>) {
    let size = 0;

    for (const cell of values.values()) {
        size += typeof cell === 'string' ? cell.length : 16;
    }

    return size;
}

function resolveColumn(columnNames: Map<string, string>, sentName: string) {
    const columnName = columnNames.get(toColumnKey(sentName));

    if (columnName === undefined) {
        throw createInvalidRequestError(`'${toShownName(sentName)}' is not a column of the data table`);
    }

    if (columnName !== sentName) {
        throw createWrongNameError(sentName, columnName);
    }

    return columnName;
}

function resolveFilters(boundTable: BoundTableI, conditions: SampleFilterI[][]) {
    const columnNames = new Map([...boundTable.columns, [ID_COLUMN, ID_COLUMN]]);

    return conditions.map((group) => group.map((filter) => resolveFilter(boundTable, columnNames, filter)));
}

function resolveFilter(
    {storedTable}: BoundTableI,
    columnNames: Map<string, string>,
    {column: sentName, operation, value}: SampleFilterI
): ResolvedFilterI {
    const column = resolveColumn(columnNames, sentName);

    const type = getColumnType(storedTable, column);

    const isEmptyCheck = operation === 'EMPTY' || operation === 'NOT_EMPTY';

    if (type === 'FILE' && !isEmptyCheck) {
        throw createInvalidRequestError(`'${column}' holds files and can only be checked for EMPTY or NOT_EMPTY`);
    }

    if (type !== 'LINK' || isEmptyCheck) {
        return {column, operation, type, value};
    }

    const linkedRowId = operation === 'EQUALS' || operation === 'NOT_EQUALS' ? toLinkedRowId(value) : undefined;

    if (linkedRowId === undefined) {
        throw createInvalidRequestError(`'${column}' can only be compared with an id.`);
    }

    return {column, operation, type, value: linkedRowId};
}

function resolveSorts({columns, storedTable}: BoundTableI, sorts: SampleSortI[]) {
    const columnNames = new Map([...columns, [ID_COLUMN, ID_COLUMN]]);

    return sorts.map(({column: sentName, direction}) => {
        const column = resolveColumn(columnNames, sentName);

        if (getColumnType(storedTable, column) === 'LINK') {
            throw createInvalidRequestError(`Rows cannot be sorted by '${column}', because it is a link.`);
        }

        return {column, direction};
    });
}

function resolveSummary(
    {columns, linkColumns, storedTable}: BoundTableI,
    {groupColumns, limit, measures, sorts}: ReturnType<typeof readSummaryQuery>
): RowSummaryI {
    const resolvedGroupColumns = groupColumns.map(({column: sentName, unit}) => {
        const column = resolveColumn(columns, sentName);

        const link = linkColumns.get(toColumnKey(column));

        const linkedRows = new Map(
            storedTable.columns.get(toColumnKey(column))?.linkedTable?.rows.map((row) => [row.id, row])
        );

        return {
            column,
            ...(link && {findLabel: (id: bigint) => toLabel(link.labelColumn, id, linkedRows.get(id))}),
            type: getColumnType(storedTable, column),
            unit,
        };
    });

    const resolvedMeasures = measures.map((measure) => {
        if (measure.column === undefined) {
            return measure;
        }

        const column = resolveColumn(columns, measure.column);

        return {...measure, column, type: getColumnType(storedTable, column)};
    });

    const names = new Set(
        [...resolvedGroupColumns.map(({column}) => column), ...measures.map(({name}) => name)].map(toColumnKey)
    );

    for (const {column} of sorts) {
        if (!names.has(toColumnKey(column))) {
            throw createInvalidRequestError(`Sort '${toShownName(column)}' names neither a group column nor a measure`);
        }
    }

    return {groupColumns: resolvedGroupColumns, limit, measures: resolvedMeasures, sorts};
}

function toColumnNames(columnNames: Iterable<string>) {
    return new Map(Array.from(columnNames, (columnName) => [toColumnKey(columnName), columnName]));
}

function toJsonRow({columns, linkColumns, storedTable, table}: BoundTableI, row: StoredRowI) {
    const entries: [string, unknown][] = [[ID_COLUMN, toJsonNumber({digits: row.id, scale: 0})]];

    if (table.operations.includes('READ')) {
        for (const [columnKey, columnName] of columns) {
            const cell = getCell(row, columnKey);
            const link = linkColumns.get(columnKey);
            const linkedTable = storedTable.columns.get(columnKey)?.linkedTable;

            if (link && cell !== null) {
                const linkedRow = linkedTable?.rows.find(({id}) => id === cell);

                entries.push([columnName, linkedRow ? toLinkValue(link, linkedRow) : null]);
            } else {
                entries.push([columnName, toJsonValue(getColumnType(storedTable, columnName), cell)]);
            }
        }
    }

    return Object.fromEntries(entries);
}

function toLabel(labelColumn: string | undefined, id: bigint, row: StoredRowI | undefined) {
    const label = row && labelColumn ? getCell(row, toColumnKey(labelColumn)) : null;

    return typeof label === 'string' && label !== '' ? label : String(id);
}

function toLinkValue(
    {columns, labelColumn}: {columns: [string, SampleColumnTypeType][]; labelColumn?: string},
    row: StoredRowI
) {
    return {
        id: toJsonNumber({digits: row.id, scale: 0}),
        label: toLabel(labelColumn, row.id, row),
        values: Object.fromEntries(
            columns.map(([columnName, type]) => [columnName, toJsonValue(type, getCell(row, toColumnKey(columnName)))])
        ),
    };
}

function toLinkedRowId(value: unknown) {
    const text = typeof value === 'string' || Number.isInteger(value) ? String(value) : '';

    return LINKED_ROW_ID_PATTERN.test(text) && BigInt(text) <= MAXIMUM_LONG ? text : undefined;
}

function toWritableValues({storedTable, writableColumns}: BoundTableI, sentValues: JsonObjectType) {
    const writableValues = new Map<string, unknown>();

    for (const [sentName, sentValue] of Object.entries(sentValues)) {
        const columnKey = toColumnKey(sentName);

        const columnName = writableColumns.get(columnKey);

        if (columnName === undefined) {
            throw createInvalidRequestError(`The app may not write the column '${toShownName(sentName)}'`);
        }

        if (columnName !== sentName) {
            throw createWrongNameError(sentName, columnName);
        }

        const isLink = storedTable.columns.get(columnKey)?.type === 'LINK';

        const value = isLink && sentValue !== null ? toLinkedRowId(sentValue) : sentValue;

        if (value === undefined) {
            throw createInvalidRequestError(`The value of '${columnName}' must be the id of a row or null.`);
        }

        writableValues.set(columnName, value);
    }

    return writableValues;
}

function createWrongNameError(sentName: string, columnName: string) {
    return createInvalidRequestError(`The column '${toShownName(sentName)}' doesn't exist, use '${columnName}'`);
}

function waitUnlessStopped(milliseconds: number, signal?: AbortSignal) {
    return new Promise<void>((resolve, reject) => {
        const stop = () => {
            clearTimeout(timeoutId);

            reject(new Error(STOPPED_MESSAGE));
        };

        const timeoutId = setTimeout(() => {
            signal?.removeEventListener('abort', stop);

            resolve();
        }, milliseconds);

        if (signal?.aborted) {
            stop();
        } else {
            signal?.addEventListener('abort', stop, {once: true});
        }
    });
}
