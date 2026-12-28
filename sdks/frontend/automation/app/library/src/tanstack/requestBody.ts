export const BODY_TIME_MS = 120_000;

const FIRST_BUFFER_BYTES = 65_536;

export type RequestBodyFailureType = 'NOT_RECEIVED' | 'TOO_LARGE';

export class RequestBodyError extends Error {
    constructor(
        readonly failure: RequestBodyFailureType,
        options?: ErrorOptions
    ) {
        super(failure === 'TOO_LARGE' ? 'The body is too large' : 'The body was not received completely', options);

        this.name = 'RequestBodyError';
    }
}

function toBodyError(error: unknown): RequestBodyError {
    const {status} = (error ?? {}) as {status?: unknown};

    return new RequestBodyError(status === 413 ? 'TOO_LARGE' : 'NOT_RECEIVED', {cause: error});
}

function getAnnouncedBytes(request: Request): number | undefined {
    const contentLength = request.headers.get('content-length');

    return contentLength !== null && /^\d+$/.test(contentLength) ? Number(contentLength) : undefined;
}

/** Refuses a body that says it is too large, without touching it. */
export function requireAnnouncedSize(request: Request, maxBytes: number): void {
    const announcedBytes = getAnnouncedBytes(request);

    if (announcedBytes !== undefined && announcedBytes > maxBytes) {
        throw new RequestBodyError('TOO_LARGE');
    }
}

async function readPieces(reader: ReadableStreamDefaultReader<Uint8Array>, maxBytes: number): Promise<Uint8Array> {
    let buffer = new Uint8Array(Math.min(maxBytes, FIRST_BUFFER_BYTES));
    let receivedBytes = 0;
    let result = await reader.read();

    while (!result.done) {
        const piece = result.value;
        const neededBytes = receivedBytes + piece.byteLength;

        if (neededBytes > maxBytes) {
            throw new RequestBodyError('TOO_LARGE');
        }

        if (neededBytes > buffer.byteLength) {
            const largerBuffer = new Uint8Array(Math.min(maxBytes, Math.max(neededBytes, buffer.byteLength * 2)));

            largerBuffer.set(buffer.subarray(0, receivedBytes));

            buffer = largerBuffer;
        }

        buffer.set(piece, receivedBytes);

        receivedBytes = neededBytes;
        result = await reader.read();
    }

    return buffer.subarray(0, receivedBytes);
}

/** Resolves with the whole body, which has at most `maxBytes` and arrives within two minutes. */
export async function readRequestBody(request: Request, maxBytes: number): Promise<Blob> {
    requireAnnouncedSize(request, maxBytes);

    const announcedBytes = getAnnouncedBytes(request);
    let bytes = new Uint8Array();

    if (request.body !== null) {
        const reader = request.body.getReader();
        let stop: () => void = () => undefined;

        const stopped = new Promise<never>((_resolve, reject) => {
            stop = () => reject(new RequestBodyError('NOT_RECEIVED'));
        });

        const timeout = setTimeout(stop, BODY_TIME_MS);

        request.signal.addEventListener('abort', stop, {once: true});

        if (request.signal.aborted) {
            stop();
        }

        try {
            bytes = await Promise.race([readPieces(reader, maxBytes), stopped]);
        } catch (error) {
            reader.cancel().catch(() => undefined);

            throw error instanceof RequestBodyError ? error : toBodyError(error);
        } finally {
            clearTimeout(timeout);
            request.signal.removeEventListener('abort', stop);
        }
    }

    if (announcedBytes !== undefined && announcedBytes !== bytes.byteLength) {
        throw new RequestBodyError('NOT_RECEIVED');
    }

    return new Blob([bytes]);
}
