import {BUSY_MESSAGE, HOST_SIZE_MESSAGE} from '../files/fileTexts';
import {
    EMPTY_MESSAGE,
    getTooLargeMessage,
    NOT_RECEIVED_MESSAGE,
    UPLOADS_OFF_MESSAGE,
} from '../generated/pictures/fileChecks';
import {getErrorName} from './errorName';
import {createFilePlaces, holdReadPlace, streamFile} from './filePlaces';
import {readRequestBody, requireAnnouncedSize, RequestBodyError} from './requestBody';
import {jsonResponse, requireContentType, RouteRefusal} from './routeRefusal';
import {readEnv} from './session';

interface UploadI {
    maxFileSizeBytes: number;
    personId: number;
    request: Request;
    requestText: string;
}

interface ReadI {
    personId: number | undefined;
    request: Request;
}

interface LoadedFileI {
    bytes: Uint8Array;
    contentDisposition: string | null;
}

export const BUSY_RETRY_SECONDS = 2;

const BYTES_PER_MEGABYTE = 1024 * 1024;

export const DEFAULT_MAX_FILE_SIZE_BYTES = 10 * BYTES_PER_MEGABYTE;

const FILE_HEADERS = {
    'cache-control': 'no-store',
    'content-security-policy': "default-src 'none'; sandbox",
    'content-type': 'application/octet-stream',
    'cross-origin-resource-policy': 'same-origin',
    'x-content-type-options': 'nosniff',
};

const VERCEL_MAX_FILE_SIZE_BYTES = 4 * BYTES_PER_MEGABYTE;

const readPlaces = createFilePlaces({all: 20, person: 4, visitors: 12});

const uploadPlaces = createFilePlaces({all: 10, person: 2, visitors: 0});

function busy(): RouteRefusal {
    return new RouteRefusal(429, 'APP_CALL_LIMIT_EXCEEDED', BUSY_MESSAGE, BUSY_RETRY_SECONDS);
}

function readFileName(request: Request): string {
    let fileName: string;

    try {
        fileName = decodeURIComponent(request.headers.get('x-bytechef-file-name') ?? '');
    } catch {
        fileName = '';
    }

    if (fileName === '') {
        throw new RouteRefusal(400, 'APP_FILE_NAME_INVALID', 'The name of the file is missing or not valid');
    }

    return fileName;
}

function toBodyRefusal(error: unknown, maxFileSizeBytes: number): unknown {
    if (!(error instanceof RequestBodyError)) {
        return error;
    }

    if (error.failure === 'NOT_RECEIVED') {
        return new RouteRefusal(408, 'APP_FILE_NOT_RECEIVED', NOT_RECEIVED_MESSAGE);
    }

    return error.cause === undefined
        ? new RouteRefusal(413, 'APP_FILE_TOO_LARGE', getTooLargeMessage(maxFileSizeBytes))
        : new RouteRefusal(413, undefined, HOST_SIZE_MESSAGE);
}

export function getHostMaxFileSizeBytes(maxFileSizeBytes: number | undefined): number {
    return maxFileSizeBytes ?? (readEnv('VERCEL') === undefined ? Infinity : VERCEL_MAX_FILE_SIZE_BYTES);
}

export function isSize(value: unknown): value is number {
    return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0;
}

export async function readBody(request: Request, maxBytes: number, requestText: string): Promise<Blob> {
    try {
        return await readRequestBody(request, maxBytes);
    } catch (error) {
        const cause = error instanceof RequestBodyError && error.failure === 'NOT_RECEIVED' ? error.cause : undefined;

        if (cause !== undefined && !request.signal.aborted) {
            console.error(`The body of a ${requestText} broke off: ${getErrorName(cause)}`);
        }

        throw error;
    }
}

export function requireValidMaxFileSize(maxFileSizeBytes: number | undefined): void {
    if (maxFileSizeBytes !== undefined && !isSize(maxFileSizeBytes)) {
        throw new Error('maxFileSizeBytes must be zero or a positive whole number of bytes');
    }
}

export async function passOnUpload(
    {maxFileSizeBytes, personId, request, requestText}: UploadI,
    send: (file: Blob, name: string) => Promise<unknown>
): Promise<Response> {
    requireContentType(request, 'application/octet-stream');

    if (maxFileSizeBytes === 0) {
        throw new RouteRefusal(413, 'APP_FILE_TOO_LARGE', UPLOADS_OFF_MESSAGE);
    }

    try {
        requireAnnouncedSize(request, maxFileSizeBytes);
    } catch (error) {
        throw toBodyRefusal(error, maxFileSizeBytes);
    }

    const name = readFileName(request);
    const release = uploadPlaces.take(personId);

    if (release === undefined) {
        throw busy();
    }

    try {
        const file = await readBody(request, maxFileSizeBytes, requestText);

        if (file.size === 0) {
            throw new RouteRefusal(400, 'APP_FILE_EMPTY', EMPTY_MESSAGE);
        }

        return jsonResponse(await send(file, name), 201);
    } catch (error) {
        throw toBodyRefusal(error, maxFileSizeBytes);
    } finally {
        release();
    }
}

export async function giveOutFile(
    {personId, request}: ReadI,
    load: (signal: AbortSignal) => Promise<LoadedFileI>
): Promise<Response> {
    const free = readPlaces.take(personId);

    if (free === undefined) {
        throw busy();
    }

    const place = holdReadPlace(free, request.signal);

    try {
        const {bytes, contentDisposition} = await load(place.signal);

        return new Response(streamFile(bytes, place), {
            headers: {...FILE_HEADERS, 'content-disposition': contentDisposition ?? 'attachment'},
        });
    } catch (error) {
        place.release();

        throw error;
    }
}
