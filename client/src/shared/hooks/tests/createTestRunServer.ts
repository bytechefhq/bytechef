interface StreamRequestI {
    body: Record<string, unknown>;
    controller?: ReadableStreamDefaultController<Uint8Array>;
    disconnected?: boolean;
    url: string;
}

export const createTestRunServer = () => {
    const encoder = new TextEncoder();
    const stoppedUrls: string[] = [];
    const streamRequests: StreamRequestI[] = [];
    const streamResponses: (Promise<never> | Response)[] = [];

    let releaseHeldStops: (() => void) | undefined;
    let stopFailure: Error | number | undefined;
    let stopFailureCount = 0;
    let stopsHeld: Promise<void> | undefined;

    const fetch = async (url: string, init: RequestInit = {}) => {
        if (url.endsWith('/stop')) {
            stoppedUrls.push(url);

            await stopsHeld;

            if (stopFailureCount === 0) {
                return new Response(null, {status: 200});
            }

            stopFailureCount--;

            if (stopFailure instanceof Error) {
                throw stopFailure;
            }

            return new Response(null, {status: stopFailure});
        }

        const streamRequest: StreamRequestI = {body: init.body ? JSON.parse(String(init.body)) : {}, url};

        streamRequests.push(streamRequest);

        const streamResponse = streamResponses.shift();

        if (streamResponse instanceof Response) {
            return streamResponse;
        }

        const aborted = new Promise<never>((_, reject) => {
            init.signal?.addEventListener('abort', () => {
                const abortError = new DOMException('Aborted', 'AbortError');

                streamRequest.disconnected = true;

                reject(abortError);

                try {
                    streamRequest.controller?.error(abortError);
                } catch {
                    return;
                }
            });
        });

        aborted.catch(() => undefined);

        if (streamResponse) {
            return Promise.race([streamResponse, aborted]);
        }

        return new Response(
            new ReadableStream<Uint8Array>({
                start: (controller) => {
                    streamRequest.controller = controller;
                },
            }),
            {status: 200}
        );
    };

    return {
        breakNextStream: () => {
            const networkError = Promise.reject(new TypeError('Failed to fetch'));

            networkError.catch(() => undefined);

            streamResponses.push(networkError);
        },
        breakStream: (streamIndex = -1) =>
            streamRequests.at(streamIndex)!.controller!.error(new TypeError('Failed to fetch')),
        end: (streamIndex = -1) => streamRequests.at(streamIndex)!.controller!.close(),
        failStops: (failure: Error | number, count = Infinity) => {
            stopFailure = failure;
            stopFailureCount = count;
        },
        fetch,
        holdNextStream: () => streamResponses.push(new Promise<never>(() => undefined)),
        holdStops: () => {
            stopsHeld = new Promise((resolve) => {
                releaseHeldStops = resolve;
            });
        },
        refuseNextStream: (status: number, problemDetail?: Record<string, unknown>) =>
            streamResponses.push(new Response(problemDetail ? JSON.stringify(problemDetail) : null, {status})),
        releaseStops: () => {
            stopsHeld = undefined;

            releaseHeldStops?.();
        },
        send: (event: string, data: unknown, streamIndex = -1) => {
            const {controller, disconnected} = streamRequests.at(streamIndex)!;

            if (!disconnected) {
                controller!.enqueue(encoder.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`));
            }
        },
        stoppedUrls,
        streamRequests,
    };
};
