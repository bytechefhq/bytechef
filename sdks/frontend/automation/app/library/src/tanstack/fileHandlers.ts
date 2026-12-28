import {BytechefAppError, isSignInRequired} from '../core/errors';
import {untilAborted} from '../core/request';
import type {AppUserAuthMode} from '../core/types';
import {
    BUSY_MESSAGE,
    HOST_SIZE_MESSAGE,
    NO_SIGN_IN_MESSAGE,
    SERVICE_FAILED_MESSAGE,
    SIGN_IN_MESSAGE,
} from '../files/fileTexts';
import {
    EMPTY_MESSAGE,
    NOT_RECEIVED_MESSAGE,
    UPLOADS_OFF_MESSAGE,
    getTooLargeMessage,
} from '../generated/pictures/fileChecks';
import type {BytechefAuthContextI} from './authMiddleware';
import {getErrorName} from './errorName';
import {createFilePlaces, holdReadPlace, streamFile} from './filePlaces';
import {readRequestBody, requireAnnouncedSize, RequestBodyError} from './requestBody';
import {isCrossSite, isOwnOrigin} from './sameOrigin';
import {readEnv} from './session';

export interface FileReadI {
    context: BytechefAuthContextI;
    /** Always text, so compare it with `String(row.id)`. */
    rowId: string;
}

export type MayRead = (request: FileReadI) => boolean | Promise<boolean>;

interface FileColumnBaseI {
    /** The File column. */
    column: string;
    tableKey: string;
    /** Whether signed-in people may add a file. Defaults to false. */
    upload?: boolean;
}

export interface OwnFileColumnI extends FileColumnBaseI {
    /** Narrows down which of their own rows a person may read. */
    mayRead?: MayRead;
    rows: 'own';
}

export interface AllFileColumnI extends FileColumnBaseI {
    /**
     * Decides who may read the file of a row. ByteChef opens every row the app may read, and row ids are easy to guess, so
     * check here that the person sees this row in the app. {@link everyRow} opens all of them.
     */
    mayRead: MayRead;
    rows: 'all';
    /** Whether people who are not signed in may read too. Defaults to false. */
    visitors?: boolean;
}

export type FileColumnI = AllFileColumnI | OwnFileColumnI;

export interface FileRouteOptionsI {
    /**
     * The app's public origin, the same as in `bytechefRequestMiddleware`. Set both behind a proxy that changes the host, or
     * every `POST` is refused.
     */
    appUrl?: string;
    /** The columns the routes open. Everything else answers 404. */
    columns: readonly FileColumnI[];
    /** The largest file the host of the app takes. ByteChef's limit applies too. Defaults to 4 MB on Vercel. */
    maxFileSizeBytes?: number;
}

export interface FileLimitI {
    maxFileSizeBytes: number;
    uploadStatus: 'ALLOWED' | 'NO_SIGN_IN' | 'SIGN_IN_NEEDED';
}

export interface FileRouteContextI {
    context: BytechefAuthContextI;
    request: Request;
}

export type FileRouteHandler = (routeContext: FileRouteContextI) => Promise<Response>;

type FindFileColumnType = (tableKey: unknown, column: unknown) => FileColumnI | undefined;

interface FileQueryI {
    column: unknown;
    key: unknown;
    purpose: 'SAVE' | 'SHOW';
    rowId: string | undefined;
}

class FileRefusal extends Error {
    constructor(
        readonly status: number,
        readonly code: string,
        message: string,
        readonly retryAfterSeconds?: number
    ) {
        super(message);

        this.name = 'FileRefusal';
    }
}

const APP_URL_HELP = 'Set appUrl in the options of the file handlers to the public URL of the app.';

const APP_URL_MISSING_WARNING = `A file request was refused because its origin is not the address of this app. ${APP_URL_HELP}`;

const APP_URL_WRONG_WARNING = `A file request was refused because appUrl is not the address people use. ${APP_URL_HELP}`;

const BUSY_RETRY_SECONDS = 2;

const BYTES_PER_MEGABYTE = 1024 * 1024;

const CODES_PASSED_ON_FROM_MAY_READ: readonly string[] = ['APP_CALL_LIMIT_EXCEEDED', 'APP_USER_TOKEN_INVALID'];

const DEFAULT_MAX_FILE_SIZE_BYTES = 10 * BYTES_PER_MEGABYTE;

const FILE_HEADERS = {
    'cache-control': 'no-store',
    'content-security-policy': "default-src 'none'; sandbox",
    'content-type': 'application/octet-stream',
    'cross-origin-resource-policy': 'same-origin',
    'x-content-type-options': 'nosniff',
};

const LARGEST_ROW_ID = BigInt('9223372036854775807');

const MAX_HINTS = 100;

const MAX_HINT_NAME_LENGTH = 100;

const MAX_QUERY_BYTES = 1024;

const NO_COLUMNS_HINT = 'The columns of the file handlers are empty, so no file can be uploaded or read.';

const PASSED_CODES: readonly string[] = [
    'APP_CALL_LIMIT_EXCEEDED',
    'APP_FILE_EMPTY',
    'APP_FILE_NAME_INVALID',
    'APP_FILE_NOT_RECEIVED',
    'APP_FILE_SPACE_EXCEEDED',
    'APP_FILE_TOO_LARGE',
    'APP_FILE_UPLOAD_NOT_FOUND',
];

const PNG_SIGNATURE = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];

const JPEG_SIGNATURE = [0xff, 0xd8, 0xff];

const RIFF_SIGNATURE = [0x52, 0x49, 0x46, 0x46];

const WEBP_SIGNATURE = [0x57, 0x45, 0x42, 0x50];

const WEBP_OFFSET = 8;

const ROW_ID = /^[1-9]\d{0,18}$/;

const VERCEL_MAX_FILE_SIZE_BYTES = 4 * BYTES_PER_MEGABYTE;

const readPlaces = createFilePlaces({all: 20, person: 4, visitors: 12});

const uploadPlaces = createFilePlaces({all: 10, person: 2, visitors: 0});

const givenHints = new Set<string>();

let hasWarnedAboutOrigin = false;

/** The `mayRead` of a column whose files everybody may read who may read any of them. */
export const everyRow: MayRead = () => true;

function requireValidOptions({appUrl, columns, maxFileSizeBytes}: FileRouteOptionsI): void {
    const names = new Set<string>();

    if (appUrl !== undefined && !isWebAddress(appUrl)) {
        throw new Error('appUrl must be an absolute URL such as https://app.example.com');
    }

    if (maxFileSizeBytes !== undefined && !isSize(maxFileSizeBytes)) {
        throw new Error('maxFileSizeBytes must be zero or a positive whole number of bytes');
    }

    for (const fileColumn of columns) {
        const {column, mayRead, rows, tableKey} = fileColumn;
        const name = `The File column '${column}' of '${tableKey}'`;
        const visitors = 'visitors' in fileColumn && fileColumn.visitors;

        if (rows !== 'all' && rows !== 'own') {
            throw new Error(`${name} needs rows: 'own' or rows: 'all'`);
        }

        if (visitors && rows === 'own') {
            throw new Error(`${name} has visitors: true, but a visitor has no rows of their own. Use rows: 'all'`);
        }

        if (visitors && typeof mayRead !== 'function') {
            throw new Error(
                `${name} has visitors: true, so it needs mayRead. Use everyRow to open the files of all rows`
            );
        }

        if (rows === 'all' && typeof mayRead !== 'function') {
            throw new Error(`${name} has rows: 'all', so it needs mayRead. Use everyRow to open the files of all rows`);
        }

        const key = JSON.stringify([tableKey, column]);

        if (names.has(key)) {
            throw new Error(`${name} is listed twice`);
        }

        names.add(key);
    }
}

function isWebAddress(url: string): boolean {
    return URL.canParse(url) && ['http:', 'https:'].includes(new URL(url).protocol);
}

function isSize(value: unknown): value is number {
    return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0;
}

function isProduction(): boolean {
    try {
        return process.env.NODE_ENV === 'production';
    } catch {
        return true;
    }
}

function giveHint(hint: string): void {
    if (isProduction() || givenHints.has(hint) || givenHints.size >= MAX_HINTS) {
        return;
    }

    givenHints.add(hint);

    console.error(hint);
}

function toHintName(name: unknown): string {
    const text = typeof name === 'string' ? name : '';

    return JSON.stringify(text.slice(0, MAX_HINT_NAME_LENGTH));
}

function notFound(): FileRefusal {
    return new FileRefusal(404, 'APP_FILE_NOT_FOUND', 'The file does not exist');
}

function busy(): FileRefusal {
    return new FileRefusal(429, 'APP_CALL_LIMIT_EXCEEDED', BUSY_MESSAGE, BUSY_RETRY_SECONDS);
}

function signInNeeded(): FileRefusal {
    return new FileRefusal(401, 'APP_USER_REQUIRED', SIGN_IN_MESSAGE);
}

function noSignIn(message: string): FileRefusal {
    return new FileRefusal(401, 'NO_SIGN_IN', message);
}

function jsonResponse(body: unknown, status: number, retryAfterSeconds?: number): Response {
    const headers = new Headers({'cache-control': 'no-store', 'x-content-type-options': 'nosniff'});

    if (retryAfterSeconds !== undefined) {
        headers.set('retry-after', String(retryAfterSeconds));
    }

    return Response.json(body, {headers, status});
}

function toColumnText({column, tableKey}: FileColumnI): string {
    return `the File column ${JSON.stringify(column)} of ${JSON.stringify(tableKey)}`;
}

function toRequestText(fileColumn: FileColumnI | undefined): string {
    return fileColumn === undefined ? 'file request' : `file request for ${toColumnText(fileColumn)}`;
}

function serviceFailed(...details: [message: string, error?: unknown]): FileRefusal {
    console.error(...details);

    return new FileRefusal(502, 'FILE_SERVICE_FAILED', SERVICE_FAILED_MESSAGE);
}

function toRefusal(error: unknown, request: Request, fileColumn: FileColumnI | undefined): FileRefusal {
    if (error instanceof FileRefusal) {
        return error;
    }

    if (error instanceof BytechefAppError) {
        const {code, message, retryAfterSeconds, status} = error;

        if (isSignInRequired(error)) {
            return new FileRefusal(401, code, SIGN_IN_MESSAGE);
        }

        if (code === 'APP_FILE_NOT_FOUND') {
            return notFound();
        }

        if (PASSED_CODES.includes(code) && status !== undefined && status >= 400) {
            return new FileRefusal(
                status,
                code,
                message,
                retryAfterSeconds ?? (status === 429 ? BUSY_RETRY_SECONDS : undefined)
            );
        }
    }

    if (request.signal.aborted) {
        return new FileRefusal(408, 'APP_FILE_NOT_RECEIVED', NOT_RECEIVED_MESSAGE);
    }

    return serviceFailed(`A ${toRequestText(fileColumn)} failed: ${getErrorName(error)}`);
}

function createFileHandler(
    options: FileRouteOptionsI,
    handle: (routeContext: FileRouteContextI, findFileColumn: FindFileColumnType) => Promise<Response>
): FileRouteHandler {
    requireValidOptions(options);

    return async (routeContext) => {
        let fileColumn: FileColumnI | undefined;

        const findFileColumn: FindFileColumnType = (tableKey, column) => {
            fileColumn = options.columns.find(
                (listedColumn) => listedColumn.tableKey === tableKey && listedColumn.column === column
            );

            return fileColumn;
        };

        try {
            return await handle(routeContext, findFileColumn);
        } catch (error) {
            const {code, message, retryAfterSeconds, status} = toRefusal(error, routeContext.request, fileColumn);

            return jsonResponse({code, message}, status, retryAfterSeconds);
        }
    };
}

function getOriginWarning(request: Request, appUrl: string | undefined): string | undefined {
    if (appUrl === undefined) {
        return isCrossSite(request, appUrl) ? APP_URL_MISSING_WARNING : undefined;
    }

    const {headers} = request;
    const isSentByApp = headers.get('sec-fetch-site') === 'same-origin' && URL.canParse(headers.get('origin') ?? '');

    return isSentByApp ? APP_URL_WRONG_WARNING : undefined;
}

function requireOwnOrigin(request: Request, appUrl: string | undefined): void {
    if (isOwnOrigin(request, appUrl)) {
        return;
    }

    const warning = getOriginWarning(request, appUrl);

    if (warning !== undefined && !hasWarnedAboutOrigin) {
        hasWarnedAboutOrigin = true;

        console.error(warning);
    }

    throw new FileRefusal(403, 'ORIGIN_NOT_ALLOWED', 'Files can be sent and read from the app itself only.');
}

function requireContentType(request: Request, expected: string): void {
    const [contentType = ''] = (request.headers.get('content-type') ?? '').split(';');

    if (contentType.trim().toLowerCase() !== expected) {
        throw new FileRefusal(415, 'UNSUPPORTED_MEDIA_TYPE', `The Content-Type must be ${expected}`);
    }
}

function toUploadStatus(user: BytechefAuthContextI['user'], userAuthMode: AppUserAuthMode): FileLimitI['uploadStatus'] {
    if (user !== undefined) {
        return 'ALLOWED';
    }

    return userAuthMode === 'NONE' ? 'NO_SIGN_IN' : 'SIGN_IN_NEEDED';
}

async function getFileLimit({bytechef, user}: BytechefAuthContextI, options: FileRouteOptionsI): Promise<FileLimitI> {
    const {maxFileSizeBytes, userAuthMode} = await bytechef.context.get();
    const hostMaxFileSizeBytes = readEnv('VERCEL') === undefined ? Infinity : VERCEL_MAX_FILE_SIZE_BYTES;

    return {
        maxFileSizeBytes: Math.min(
            isSize(maxFileSizeBytes) ? maxFileSizeBytes : DEFAULT_MAX_FILE_SIZE_BYTES,
            options.maxFileSizeBytes ?? hostMaxFileSizeBytes
        ),
        uploadStatus: toUploadStatus(user, userAuthMode),
    };
}

function readFileName(request: Request): string {
    let fileName: string;

    try {
        fileName = decodeURIComponent(request.headers.get('x-bytechef-file-name') ?? '');
    } catch {
        fileName = '';
    }

    if (fileName === '') {
        throw new FileRefusal(400, 'APP_FILE_NAME_INVALID', 'The name of the file is missing or not valid');
    }

    return fileName;
}

function toBodyRefusal(error: unknown, maxFileSizeBytes: number): unknown {
    if (!(error instanceof RequestBodyError)) {
        return error;
    }

    if (error.failure === 'NOT_RECEIVED') {
        return new FileRefusal(408, 'APP_FILE_NOT_RECEIVED', NOT_RECEIVED_MESSAGE);
    }

    const message = error.cause === undefined ? getTooLargeMessage(maxFileSizeBytes) : HOST_SIZE_MESSAGE;

    return new FileRefusal(413, 'APP_FILE_TOO_LARGE', message);
}

async function readBody(request: Request, maxBytes: number, fileColumn?: FileColumnI): Promise<Blob> {
    try {
        return await readRequestBody(request, maxBytes);
    } catch (error) {
        const cause = error instanceof RequestBodyError && error.failure === 'NOT_RECEIVED' ? error.cause : undefined;

        if (cause !== undefined && !request.signal.aborted) {
            console.error(`The body of a ${toRequestText(fileColumn)} broke off: ${getErrorName(cause)}`);
        }

        throw error;
    }
}

function toRowId(rowId: unknown): string | undefined {
    const text = typeof rowId === 'number' && Number.isSafeInteger(rowId) ? String(rowId) : rowId;

    return typeof text === 'string' && ROW_ID.test(text) && BigInt(text) <= LARGEST_ROW_ID ? text : undefined;
}

async function readFileQuery(request: Request): Promise<FileQueryI> {
    let body: Blob;

    try {
        body = await readBody(request, MAX_QUERY_BYTES);
    } catch (error) {
        if (error instanceof RequestBodyError && error.failure === 'TOO_LARGE') {
            throw new FileRefusal(413, 'REQUEST_TOO_LARGE', 'The request is too large');
        }

        throw new FileRefusal(408, 'REQUEST_NOT_RECEIVED', 'The request was not received completely');
    }

    let query: unknown;

    try {
        query = JSON.parse(await body.text());
    } catch {
        query = undefined;
    }

    const {column, key, purpose = 'SAVE', rowId} = (query ?? {}) as Record<string, unknown>;

    if (typeof query !== 'object' || query === null || (purpose !== 'SAVE' && purpose !== 'SHOW')) {
        throw new FileRefusal(400, 'REQUEST_INVALID', 'The request is not valid');
    }

    return {column, key, purpose, rowId: toRowId(rowId)};
}

function isPassedOnFromMayRead(error: unknown): boolean {
    return error instanceof BytechefAppError && CODES_PASSED_ON_FROM_MAY_READ.includes(error.code);
}

async function requireMayRead(fileColumn: FileColumnI, read: FileReadI, signal: AbortSignal): Promise<void> {
    const {mayRead} = fileColumn;

    if (mayRead === undefined) {
        return;
    }

    let isAllowed: boolean;

    try {
        isAllowed = await untilAborted(Promise.resolve(mayRead(read)), signal);
    } catch (error) {
        if (signal.aborted || isPassedOnFromMayRead(error)) {
            throw error;
        }

        const message = `mayRead of ${toColumnText(fileColumn)} failed: ${getErrorName(error)}`;

        throw isProduction() || error instanceof BytechefAppError
            ? serviceFailed(message)
            : serviceFailed(message, error);
    }

    if (isAllowed !== true) {
        throw notFound();
    }
}

function startsWith(bytes: Uint8Array, signature: readonly number[], offset = 0): boolean {
    return signature.every((byte, index) => bytes[offset + index] === byte);
}

function isShownPicture(bytes: Uint8Array): boolean {
    return (
        startsWith(bytes, JPEG_SIGNATURE) ||
        startsWith(bytes, PNG_SIGNATURE) ||
        (startsWith(bytes, RIFF_SIGNATURE) && startsWith(bytes, WEBP_SIGNATURE, WEBP_OFFSET))
    );
}

/**
 * `GET /api/files/uploads`: how large a file may be, and whether this visitor may upload at all. Answers 404 while
 * `columns` is empty.
 */
export function fileLimitHandler(options: FileRouteOptionsI): FileRouteHandler {
    return createFileHandler(options, async ({context}) => {
        if (options.columns.length === 0) {
            giveHint(NO_COLUMNS_HINT);

            throw notFound();
        }

        return jsonResponse(await getFileLimit(context, options), 200);
    });
}

/**
 * `POST /api/files/uploads?key=&column=`: passes the file in the body on to ByteChef and answers 201 with the upload, which
 * an insert or an update takes as the value of the column. The body is `application/octet-stream` and the name comes
 * percent-encoded in `X-ByteChef-File-Name`. Everything is checked before the body is read. The bytes go on as they are, so
 * a photo keeps the place where it was taken.
 */
export function uploadFileHandler(options: FileRouteOptionsI): FileRouteHandler {
    return createFileHandler(options, async ({context, request}, findFileColumn) => {
        requireOwnOrigin(request, options.appUrl);

        const {searchParams} = new URL(request.url);
        const columnName = searchParams.get('column');
        const key = searchParams.get('key');

        const fileColumn = findFileColumn(key, columnName);

        if (fileColumn?.upload !== true) {
            giveHint(
                `The File column ${toHintName(columnName)} of ${toHintName(key)} is not in the columns of the file handlers with upload: true, so an upload was refused.`
            );

            throw notFound();
        }

        const {maxFileSizeBytes, uploadStatus} = await getFileLimit(context, options);
        const {bytechef, user} = context;

        if (uploadStatus === 'NO_SIGN_IN') {
            throw noSignIn(NO_SIGN_IN_MESSAGE);
        }

        if (user === undefined) {
            throw signInNeeded();
        }

        requireContentType(request, 'application/octet-stream');

        if (maxFileSizeBytes === 0) {
            throw new FileRefusal(413, 'APP_FILE_TOO_LARGE', UPLOADS_OFF_MESSAGE);
        }

        try {
            requireAnnouncedSize(request, maxFileSizeBytes);
        } catch (error) {
            throw toBodyRefusal(error, maxFileSizeBytes);
        }

        const name = readFileName(request);
        const release = uploadPlaces.take(user.id);

        if (release === undefined) {
            throw busy();
        }

        try {
            const file = await readBody(request, maxFileSizeBytes, fileColumn);

            if (file.size === 0) {
                throw new FileRefusal(400, 'APP_FILE_EMPTY', EMPTY_MESSAGE);
            }

            const {column, rows, tableKey} = fileColumn;

            return jsonResponse(
                await bytechef.tables[rows].uploadFile(tableKey, column, file, {name, signal: request.signal}),
                201
            );
        } catch (error) {
            throw toBodyRefusal(error, maxFileSizeBytes);
        } finally {
            release();
        }
    });
}

/**
 * `POST /api/files/content` with `{key, rowId, column, purpose}` as JSON: the file of a row, always as an attachment of the
 * type `application/octet-stream`, so that an uploaded web page never runs as a page of the app. With the purpose `SHOW`
 * only a JPEG, PNG or WebP picture is given out, since ByteChef lists only the other reads in the activity of the app. A file
 * that is missing, that `mayRead` refuses or whose column is not listed answers the same 404.
 */
export function readFileHandler(options: FileRouteOptionsI): FileRouteHandler {
    return createFileHandler(options, async ({context, request}, findFileColumn) => {
        requireOwnOrigin(request, options.appUrl);

        if (options.columns.length === 0) {
            giveHint(NO_COLUMNS_HINT);

            throw notFound();
        }

        requireContentType(request, 'application/json');

        const {column: columnName, key, purpose, rowId} = await readFileQuery(request);
        const fileColumn = findFileColumn(key, columnName);

        if (fileColumn === undefined) {
            giveHint(
                `The File column ${toHintName(columnName)} of ${toHintName(key)} is not in the columns of the file handlers, so a read was refused.`
            );

            throw notFound();
        }

        const {bytechef, user} = context;

        if (user === undefined && !(fileColumn.rows === 'all' && fileColumn.visitors === true)) {
            const {userAuthMode} = await bytechef.context.get();

            throw userAuthMode === 'NONE'
                ? noSignIn("This file can't be opened, because this app has no sign-in.")
                : signInNeeded();
        }

        if (rowId === undefined) {
            throw notFound();
        }

        const free = readPlaces.take(user?.id);

        if (free === undefined) {
            throw busy();
        }

        const {column, rows, tableKey} = fileColumn;
        const place = holdReadPlace(free, request.signal);

        try {
            await requireMayRead(fileColumn, {context, rowId}, place.signal);

            const file = await bytechef.tables[rows].getFile(tableKey, rowId, column, {purpose, signal: place.signal});
            const bytes = new Uint8Array(await file.arrayBuffer());

            if (purpose === 'SHOW' && !isShownPicture(bytes)) {
                throw notFound();
            }

            return new Response(streamFile(bytes, place), {
                headers: {
                    ...FILE_HEADERS,
                    'content-disposition': file.headers.get('content-disposition') ?? 'attachment',
                },
            });
        } catch (error) {
            place.release();

            throw error;
        }
    });
}
