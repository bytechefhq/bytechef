import type {CallOptions} from './connections';
import {BytechefAppError} from './errors';
import type {Requester, RequestOptions, RequestResult} from './request';
import {expectArray, expectObject, invalidResponse} from './response';
import type {
    AppTable,
    RowId,
    TableFileUpload,
    TableOptions,
    TableOptionsQuery,
    TablePage,
    TableQuery,
    TableRow,
    TableSummary,
    TableSummaryQuery,
} from './types';

export interface GetFileOptions extends CallOptions {
    /** `SHOW` when the app only shows the file. Otherwise ByteChef lists the read in the activity of the app. */
    purpose?: 'SAVE' | 'SHOW';
}

export interface UploadFileOptions extends CallOptions {
    /** The name of the file. A `File` brings its own; a `Blob` needs this one. */
    name?: string;
}

export interface TableCalls {
    delete(tableKey: string, rowId: RowId, options?: CallOptions): Promise<void>;
    /**
     * Resolves with the whole file, as an attachment. A route that passes it on returns it as it is, because its headers
     * keep a file with a script in it from running as a page of the app.
     */
    getFile(tableKey: string, rowId: RowId, column: string, options?: GetFileOptions): Promise<Response>;
    /** Resolves with the new row, or with its `id` only when the app may not read the table. */
    insert(tableKey: string, values: Record<string, unknown>, options?: CallOptions): Promise<TableRow>;
    list(tableKey: string, query?: TableQuery, options?: CallOptions): Promise<TablePage>;
    /** The rows a link column may point to: all rows of the linked table, also in `tables.own`. */
    options(tableKey: string, query: TableOptionsQuery, options?: CallOptions): Promise<TableOptions>;
    summarize(tableKey: string, query: TableSummaryQuery, options?: CallOptions): Promise<TableSummary>;
    /** Resolves with the row after the update, or with its `id` only when the app may not read the table. */
    update(tableKey: string, rowId: RowId, values: Record<string, unknown>, options?: CallOptions): Promise<TableRow>;
    /**
     * Stores the file until an insert or an update takes the answer as the value of the column. Always needs a signed-in
     * person. The bytes are sent as they are, so a photo keeps the place where it was taken.
     */
    uploadFile(tableKey: string, column: string, file: Blob, options?: UploadFileOptions): Promise<TableFileUpload>;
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

const FILE_HEADERS: readonly string[] = [
    'cache-control',
    'content-disposition',
    'content-security-policy',
    'content-type',
    'cross-origin-resource-policy',
    'x-content-type-options',
];

const FILE_NAME_HEADER = 'x-bytechef-file-name';

const FILE_TIMEOUT_MS = 130_000;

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

function requireExactRowId(rowId: RowId): void {
    if (typeof rowId === 'number' && !Number.isSafeInteger(rowId)) {
        throw new RangeError('The row id is not a number JavaScript holds exactly; pass it as the text it came as');
    }
}

function rowPath(tableKey: string, rowId: RowId): string {
    requireExactRowId(rowId);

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

function isUpload(value: unknown): value is TableFileUpload {
    return isRecord(value) && typeof value['uploadId'] === 'string' && value['id'] === undefined;
}

function shortenUploads(values: Record<string, unknown>): Record<string, unknown> {
    if (!isRecord(values) || !Object.values(values).some(isUpload)) {
        return values;
    }

    return Object.fromEntries(
        Object.entries(values).map(([column, value]) => [column, isUpload(value) ? {uploadId: value.uploadId} : value])
    );
}

function encodeFileName(name: string): string {
    return encodeURIComponent(name.replace(/\p{Cs}/gu, '\ufffd'));
}

function requireFileName(file: Blob, name: string | undefined): string {
    const fileName = name ?? (file as Partial<File> | undefined)?.name;

    if (!(file instanceof Blob) || typeof fileName !== 'string') {
        throw new TypeError('Pass a File, or a Blob together with the name option');
    }

    return fileName;
}

function isProtected(headers: Record<string, string>): boolean {
    const [contentTypeOptions = ''] = (headers['x-content-type-options'] ?? '').split(',');

    return (
        /^\s*attachment\s*(;|$)/i.test(headers['content-disposition'] ?? '') &&
        contentTypeOptions.trim().toLowerCase() === 'nosniff' &&
        (headers['content-security-policy'] ?? '').trim() !== ''
    );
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

        async getFile(tableKey, rowId, column, {purpose, signal} = {}) {
            requireExactRowId(rowId);

            const path = `${tablePath(tableKey)}/files`;
            const {
                data,
                headers = {},
                status,
            } = await request<ArrayBuffer>({
                body: {column, purpose, rowId},
                method: 'POST',
                minTimeoutMs: FILE_TIMEOUT_MS,
                path,
                query: {rows},
                response: 'bytes',
                signal,
            });

            if (status !== 200 || !isProtected(headers)) {
                throw invalidResponse(status, path, 'a file and the headers that keep it from running in a browser');
            }

            return new Response(data, {
                headers: Object.entries(headers).filter(([name]) => FILE_HEADERS.includes(name)),
            });
        },

        async insert(tableKey, values, options = {}) {
            const path = `${tablePath(tableKey)}/rows`;

            return toRow(await send('POST', path, {values: shortenUploads(values)}, options), path);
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

            return toRow(await send('PATCH', path, {values: shortenUploads(values)}, options), path);
        },

        async uploadFile(tableKey, column, file, {name, signal} = {}) {
            const fileName = requireFileName(file, name);
            const path = `${tablePath(tableKey)}/uploads`;
            const result = await request({
                bytes: file,
                headers: {[FILE_NAME_HEADER]: encodeFileName(fileName)},
                method: 'POST',
                minTimeoutMs: FILE_TIMEOUT_MS,
                path,
                query: {column, rows},
                signal,
            });
            const upload = expectObject<TableFileUpload>(result, path);

            if (!upload.uploadId || !isUpload(upload) || typeof upload.isPicture !== 'boolean') {
                throw invalidResponse(result.status, path, 'an upload with its uploadId and isPicture');
            }

            return upload;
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
