export const BODY_TIME_MS = 120_000;

export type RequestBodyFailureType = 'NOT_RECEIVED' | 'TOO_LARGE';

export class RequestBodyError extends Error {
    constructor(readonly failure: RequestBodyFailureType) {
        super(failure === 'TOO_LARGE' ? 'The body is too large' : 'The body was not received completely');

        this.name = 'RequestBodyError';
    }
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

/** Resolves with the whole body, which has at most `maxBytes` and arrives within two minutes. */
export async function readRequestBody(request: Request, maxBytes: number): Promise<Blob> {
    requireAnnouncedSize(request, maxBytes);

    const announcedBytes = getAnnouncedBytes(request);
    const pieces: Uint8Array[] = [];
    let receivedBytes = 0;

    if (request.body !== null) {
        const reader = request.body.getReader();
        let stop: () => void = () => undefined;

        const stopped = new Promise<never>((_resolve, reject) => {
            stop = () => reject(new RequestBodyError('NOT_RECEIVED'));
        });

        stopped.catch(() => undefined);

        const timeout = setTimeout(stop, BODY_TIME_MS);

        request.signal.addEventListener('abort', stop, {once: true});

        if (request.signal.aborted) {
            stop();
        }

        try {
            let result = await Promise.race([reader.read(), stopped]);

            while (!result.done) {
                receivedBytes += result.value.byteLength;

                if (receivedBytes > maxBytes) {
                    throw new RequestBodyError('TOO_LARGE');
                }

                pieces.push(result.value);

                result = await Promise.race([reader.read(), stopped]);
            }
        } catch (error) {
            reader.cancel().catch(() => undefined);

            throw error instanceof RequestBodyError ? error : new RequestBodyError('NOT_RECEIVED');
        } finally {
            clearTimeout(timeout);
            request.signal.removeEventListener('abort', stop);
        }
    }

    if (announcedBytes !== undefined && announcedBytes !== receivedBytes) {
        throw new RequestBodyError('NOT_RECEIVED');
    }

    return new Blob(pieces);
}
