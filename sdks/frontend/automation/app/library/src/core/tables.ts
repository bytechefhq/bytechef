import type {CallOptions} from './connections';
import {BytechefAppError} from './errors';
import type {Requester, RequestOptions, RequestResult} from './request';
import {expectArray, expectObject, invalidResponse} from './response';
import type {
    AppTable,
    RowId,
    TableOptions,
    TableOptionsQuery,
    TablePage,
    TableQuery,
    TableRow,
    TableSummary,
    TableSummaryQuery,
} from './types';

export interface TableCalls {
    delete(tableKey: string, rowId: RowId, options?: CallOptions): Promise<void>;
    /** Resolves with the new row, or with its `id` only when the app may not read the table. */
    insert(tableKey: string, values: Record<string, unknown>, options?: CallOptions): Promise<TableRow>;
    list(tableKey: string, query?: TableQuery, options?: CallOptions): Promise<TablePage>;
    /** The rows a link column may point to: all rows of the linked table, also in `tables.own`. */
    options(tableKey: string, query: TableOptionsQuery, options?: CallOptions): Promise<TableOptions>;
    summarize(tableKey: string, query: TableSummaryQuery, options?: CallOptions): Promise<TableSummary>;
    /** Resolves with the row after the update, or with its `id` only when the app may not read the table. */
    update(tableKey: string, rowId: RowId, values: Record<string, unknown>, options?: CallOptions): Promise<TableRow>;
}

export interface TablesApi {
    /** The rows of everybody. Refused for a table with an owner column. */
    all: TableCalls;
    /**
     * Only the rows of the signed-in person, so the client needs a `userToken`; without one a call throws
     * `APP_USER_REQUIRED`. Refused for a table without an owner column.
     */
    own: TableCalls;
    /** The tables the app may use, with their columns and operations but no rows, from `GET /tables`. */
    describe(options?: CallOptions): Promise<AppTable[]>;
}

const TABLES_PATH = '/tables';

function encodeSegment(segment: unknown): string {
    if (typeof segment !== 'string' || segment === '' || segment === '.' || segment === '..') {
        throw new BytechefAppError(
            'INVALID_PATH',
            "A table key must be a text and a row id a text or a number, and neither may be empty, '.' or '..'"
        );
    }

    return encodeURIComponent(segment);
}

function tablePath(tableKey: string): string {
    return `${TABLES_PATH}/${encodeSegment(tableKey)}`;
}

function rowPath(tableKey: string, rowId: RowId): string {
    if (typeof rowId === 'number' && !Number.isSafeInteger(rowId)) {
        throw new RangeError('The row id is not a number JavaScript holds exactly; pass it as the text it came as');
    }

    return `${tablePath(tableKey)}/rows/${encodeSegment(typeof rowId === 'number' ? String(rowId) : rowId)}`;
}

function isExact(value: number): boolean {
    return Number.isInteger(value) ? Number.isSafeInteger(value) : Number.isFinite(value);
}

function requireExactNumbers(body: unknown): void {
    JSON.stringify(body, (name, value: unknown) => {
        if (typeof value === 'number' && !isExact(value)) {
            throw new RangeError(`'${name}' is not a number JavaScript holds exactly; send a large number as text`);
        }

        return value;
    });
}

function isRecord(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function hasRowId(value: unknown): boolean {
    return (
        isRecord(value) &&
        (Number.isSafeInteger(value['id']) || (typeof value['id'] === 'string' && value['id'] !== ''))
    );
}

function isGroup(value: unknown): boolean {
    return isRecord(value) && isRecord(value['keys']) && isRecord(value['values']);
}

function isListOf(value: unknown, isItem: (item: unknown) => boolean): boolean {
    return Array.isArray(value) && value.every(isItem);
}

function toRow(result: RequestResult<unknown>, path: string): TableRow {
    const row = expectObject<TableRow>(result, path);

    if (!hasRowId(row)) {
        throw invalidResponse(result.status, path, 'a row with its id');
    }

    return row;
}

function createTableCalls(request: Requester, rows: AppTable['rows']): TableCalls {
    const send = (
        method: RequestOptions['method'],
        path: string,
        body: unknown,
        options: CallOptions
    ): Promise<RequestResult<unknown>> => {
        requireExactNumbers(body);

        return request({body, method, path, query: {rows}, signal: options.signal});
    };

    return {
        async delete(tableKey, rowId, options = {}) {
            const path = rowPath(tableKey, rowId);
            const {status} = await send('DELETE', path, undefined, options);

            if (status !== 204) {
                throw invalidResponse(status, path, 'the empty answer 204 of a deleted row');
            }
        },

        async insert(tableKey, values, options = {}) {
            const path = `${tablePath(tableKey)}/rows`;

            return toRow(await send('POST', path, {values}, options), path);
        },

        async list(tableKey, query = {}, options = {}) {
            const path = `${tablePath(tableKey)}/rows/query`;
            const result = await send('POST', path, query, options);
            const page = expectObject<TablePage>(result, path);

            if (!isListOf(page.rows, hasRowId) || typeof page.total !== 'number') {
                throw invalidResponse(result.status, path, 'rows with their ids and a total');
            }

            return page;
        },

        async options(tableKey, query, options = {}) {
            const path = `${tablePath(tableKey)}/options`;
            const result = await send('POST', path, query, options);
            const tableOptions = expectObject<TableOptions>(result, path);

            if (!isListOf(tableOptions.options, hasRowId) || typeof tableOptions.isTruncated !== 'boolean') {
                throw invalidResponse(result.status, path, 'options with their ids and isTruncated');
            }

            return tableOptions;
        },

        async summarize(tableKey, query, options = {}) {
            const path = `${tablePath(tableKey)}/summary`;
            const result = await send('POST', path, query, options);
            const summary = expectObject<TableSummary>(result, path);

            if (!isListOf(summary.groups, isGroup) || typeof summary.isTruncated !== 'boolean') {
                throw invalidResponse(result.status, path, 'groups with keys and values and isTruncated');
            }

            return summary;
        },

        async update(tableKey, rowId, values, options = {}) {
            const path = rowPath(tableKey, rowId);

            return toRow(await send('PATCH', path, {values}, options), path);
        },
    };
}

export function createTablesApi(request: Requester): TablesApi {
    return {
        all: createTableCalls(request, 'ALL'),

        async describe(options = {}) {
            return expectArray<AppTable>(
                await request({method: 'GET', path: TABLES_PATH, signal: options.signal}),
                TABLES_PATH
            );
        },

        own: createTableCalls(request, 'OWN'),
    };
}
