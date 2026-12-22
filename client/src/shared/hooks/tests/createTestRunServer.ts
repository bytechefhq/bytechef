interface StreamRequestI {
    body: Record<string, unknown>;
    controller?: ReadableStreamDefaultController<Uint8Array>;
    url: string;
}

export const createTestRunServer = () => {
    const encoder = new TextEncoder();
    const stoppedUrls: string[] = [];
    const streamRequests: StreamRequestI[] = [];
    const streamResponses: (number | Promise<never> | undefined)[] = [];

    let stopFailure: Error | number | undefined;

    const fetch = async (url: string, init: RequestInit = {}) => {
        if (url.endsWith('/stop')) {
            stoppedUrls.push(url);

            if (stopFailure instanceof Error) {
                throw stopFailure;
            }

            if (stopFailure) {
                return new Response(null, {status: stopFailure});
            }

            return new Response(null, {status: 200});
        }

        const streamRequest: StreamRequestI = {body: JSON.parse(String(init.body)), url};

        streamRequests.push(streamRequest);

        const streamResponse = streamResponses.shift();

        if (typeof streamResponse === 'number') {
            return new Response(null, {status: streamResponse});
        }

        const aborted = new Promise<never>((_, reject) => {
            init.signal?.addEventListener('abort', () => {
                const abortError = new DOMException('Aborted', 'AbortError');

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
        end: () => streamRequests.at(-1)!.controller!.close(),
        failStops: (failure: Error | number) => {
            stopFailure = failure;
        },
        fetch,
        holdNextStream: () => streamResponses.push(new Promise<never>(() => undefined)),
        refuseNextStream: (status: number) => streamResponses.push(status),
        send: (event: string, data: unknown) =>
            streamRequests
                .at(-1)!
                .controller!.enqueue(encoder.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)),
        stoppedUrls,
        streamRequests,
    };
};
