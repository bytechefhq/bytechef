import {vi} from 'vitest';

export interface SentRequestI {
    body: unknown;
    credentials?: RequestCredentials;
    headers: Record<string, string>;
    method: string;
    progress: (loaded: number, total: number) => void;
    signal?: AbortSignal;
    time: number;
    timeout?: number;
    url: string;
    via: 'fetch' | 'xhr';
}

export type AnswerRequestType = (request: SentRequestI) => Promise<Response> | Response;

export function opaqueRedirect(): Response {
    return Object.defineProperties(new Response(null), {
        ok: {value: false},
        status: {value: 0},
        type: {value: 'opaqueredirect'},
    });
}

function breakOffOnAbort(response: Response, signal: AbortSignal | undefined): Response {
    if (!response.body || !signal) {
        return response;
    }

    const reader = response.body.getReader();

    const body = new ReadableStream<Uint8Array>(
        {
            cancel: (reason) => reader.cancel(reason),
            pull: async (controller) => {
                const {done, value} = await reader.read();

                if (signal.aborted) {
                    return;
                }

                if (done) {
                    controller.close();
                } else {
                    controller.enqueue(value);
                }
            },
            start: (controller) =>
                signal.addEventListener('abort', () => {
                    controller.error(signal.reason);

                    void reader.cancel(signal.reason).catch(() => undefined);
                }),
        },
        {highWaterMark: 0}
    );

    return new Response(body, {headers: response.headers, status: response.status});
}

export function installBrowser(answer: AnswerRequestType): SentRequestI[] {
    const requests: SentRequestI[] = [];

    class FakeXMLHttpRequest extends EventTarget {
        responseText = '';
        status = 0;
        timeout = 0;
        upload = new EventTarget();

        private readonly abortController = new AbortController();
        private answerHeaders = new Headers();
        private readonly headers: Record<string, string> = {};
        private isEnded = false;
        private method = '';
        private timeoutId: ReturnType<typeof setTimeout> | undefined;
        private url = '';

        abort() {
            this.abortController.abort();

            this.end('abort');
        }

        getResponseHeader(name: string) {
            return this.answerHeaders.get(name);
        }

        open(method: string, url: string) {
            this.method = method;
            this.url = url;
        }

        send(body: unknown) {
            const request: SentRequestI = {
                body,
                headers: this.headers,
                method: this.method,
                progress: (loaded, total) =>
                    this.upload.dispatchEvent(new ProgressEvent('progress', {lengthComputable: true, loaded, total})),
                signal: this.abortController.signal,
                time: performance.now(),
                timeout: this.timeout,
                url: this.url,
                via: 'xhr',
            };

            requests.push(request);

            this.timeoutId = setTimeout(() => this.end('timeout'), this.timeout);

            void this.receive(request);
        }

        setRequestHeader(name: string, value: string) {
            this.headers[name] = value;
        }

        private end(type: string) {
            if (!this.isEnded) {
                this.isEnded = true;

                clearTimeout(this.timeoutId);

                this.dispatchEvent(new ProgressEvent(type));
            }
        }

        private async receive(request: SentRequestI) {
            try {
                const response = await answer(request);

                this.answerHeaders = response.headers;
                this.responseText = await response.text();
                this.status = response.status;

                this.end('load');
            } catch {
                this.end('error');
            }
        }
    }

    const fakeFetch = (url: string, init: RequestInit = {}) =>
        new Promise<Response>((resolve, reject) => {
            const signal = init.signal ?? undefined;

            const request: SentRequestI = {
                body: init.body,
                credentials: init.credentials,
                headers: {...(init.headers as Record<string, string>)},
                method: init.method ?? 'GET',
                progress: () => undefined,
                signal,
                time: performance.now(),
                url,
                via: 'fetch',
            };

            requests.push(request);

            signal?.addEventListener('abort', () => reject(signal.reason));

            const receive = async () => {
                const response = await answer(request);

                const isRedirect = response.status >= 300 && response.status < 400;

                if (isRedirect && init.redirect !== 'manual') {
                    throw new TypeError('The fake browser does not follow redirects');
                }

                return isRedirect ? opaqueRedirect() : breakOffOnAbort(response, signal);
            };

            receive().then(resolve, reject);
        });

    vi.stubGlobal('fetch', vi.fn(fakeFetch));
    vi.stubGlobal('XMLHttpRequest', FakeXMLHttpRequest);

    return requests;
}
