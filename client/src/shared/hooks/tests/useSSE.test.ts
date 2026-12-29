import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {extractStreamChunk} from '../../util/stream-utils';
import {SSERequestType, useSSE} from '../useSSE';

const encoder = new TextEncoder();

function makeStream() {
    let controller: ReadableStreamDefaultController<Uint8Array> | null = null;
    const stream = new ReadableStream<Uint8Array>({
        start(c) {
            controller = c;
        },
    });
    return {
        close: () => controller?.close(),
        controller: () => controller!,
        enqueue: (s: string) => controller?.enqueue(encoder.encode(s)),
        stream,
    } as const;
}

describe('useSSE', () => {
    const originalFetch = global.fetch;

    afterEach(() => {
        global.fetch = originalFetch;
        vi.restoreAllMocks();
    });

    it('dispatches custom handlers and sets connection state', async () => {
        const rs = makeStream();
        const fetchSpy = vi
            .fn<typeof fetch>()
            .mockImplementation(() =>
                Promise.resolve(new Response(rs.stream, {headers: {'Content-Type': 'text/event-stream'}, status: 200}))
            );

        global.fetch = fetchSpy;

        const onStart = vi.fn();
        const onResult = vi.fn();

        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        const {result} = renderHook(() => useSSE(req, {eventHandlers: {result: onResult, start: onStart}}));

        // initial state
        expect(result.current.connectionState).toBe('CONNECTING');

        // push two events
        act(() => {
            rs.enqueue('event: start\n');
            rs.enqueue('data: {"jobId":"123"}\n\n');
            rs.enqueue('event: result\n');
            rs.enqueue('data: {"ok":true}\n\n');
            rs.close();
        });

        // handlers called with objects (async)
        await waitFor(() => expect(onStart).toHaveBeenCalledWith({jobId: '123'}));
        await waitFor(() => expect(onResult).toHaveBeenCalledWith({ok: true}));

        // stream closed
        await waitFor(() => expect(result.current.connectionState).toBe('CLOSED'));
        expect(result.current.error).toBeNull();
        expect(fetchSpy).toHaveBeenCalledTimes(1);
    });

    it('uses default handler when no custom event matches and exposes parsed data', async () => {
        const rs = makeStream();

        const fetchSpy = vi.fn<typeof fetch>().mockResolvedValue(new Response(rs.stream, {status: 200}));
        global.fetch = fetchSpy;

        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        const {result} = renderHook(() => useSSE<{num: number}>(req));

        act(() => {
            rs.enqueue('data: {"num":7}\n\n');
            rs.close();
        });

        await waitFor(() => expect(result.current.data).toEqual({num: 7}));
        await waitFor(() => expect(result.current.connectionState).toBe('CLOSED'));
    });

    it('close() aborts the fetch and moves to CLOSED without error', async () => {
        const rs = makeStream();
        const abortSpy = vi.fn();
        /* eslint-disable-next-line @typescript-eslint/no-explicit-any */
        const fetchMock = vi.fn<typeof fetch>().mockImplementation((input: any, init?: RequestInit) => {
            // Capture abort signal and spy on abort
            (init?.signal as AbortSignal | undefined)?.addEventListener('abort', abortSpy);
            return Promise.resolve(new Response(rs.stream, {status: 200}));
        });

        global.fetch = fetchMock;

        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        const {result} = renderHook(() => useSSE(req));

        act(() => {
            result.current.close();
        });

        expect(abortSpy).toHaveBeenCalled();
        await waitFor(() => expect(result.current.connectionState).toBe('CLOSED'));
        expect(result.current.error).toBeNull();
    });

    it('updates to latest handlers without reconnecting', async () => {
        const rs = makeStream();
        const fetchSpy = vi.fn<typeof fetch>().mockResolvedValue(new Response(rs.stream, {status: 200}));

        global.fetch = fetchSpy;

        const h1 = {start: vi.fn()};
        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        const {rerender} = renderHook(({handlers}) => useSSE(req, {eventHandlers: handlers}), {
            initialProps: {handlers: h1},
        });

        // Update handlers after mount
        const h2 = {start: vi.fn()};
        rerender({handlers: h2});

        // Emit start event after update -> only new handler should be called
        act(() => {
            rs.enqueue('event: start\n');
            rs.enqueue('data: {"jobId":"99"}\n\n');
            rs.close();
        });

        expect(h1.start).not.toHaveBeenCalled();
        await waitFor(() => expect(h2.start).toHaveBeenCalledWith({jobId: '99'}));
        expect(fetchSpy).toHaveBeenCalledTimes(1); // no reconnect
    });

    it('preserves spaces between words in streamed data', async () => {
        const rs = makeStream();
        const fetchSpy = vi
            .fn<typeof fetch>()
            .mockImplementation(() =>
                Promise.resolve(new Response(rs.stream, {headers: {'Content-Type': 'text/event-stream'}, status: 200}))
            );

        global.fetch = fetchSpy;

        const onStream = vi.fn();

        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        renderHook(() => useSSE(req, {eventHandlers: {stream: onStream}}));

        // Push events with leading spaces
        act(() => {
            // Typical SSE data line has a space after "data:"
            // Specification says: "If line starts with 'data:', then: Let value be the subset of line from the first character after the colon to the end of the line. If value starts with a U+0020 SPACE character, remove it from value."

            // Case 1: "data:Hello" -> should result in "Hello"
            rs.enqueue('event: stream\n');
            rs.enqueue('data:Hello\n\n');

            // Case 2: "data: Hello" (one space) -> should result in "Hello" (spec says remove it)
            rs.enqueue('event: stream\n');
            rs.enqueue('data: Hello\n\n');

            // Case 3: "data:  how" (two spaces) -> should result in " how"
            rs.enqueue('event: stream\n');
            rs.enqueue('data:  how\n\n');

            // Case 4: JSON encoded " world" (robust way)
            // "data: \" world\"" (one space before quote from protocol) -> results in "\" world\"" -> JSON.parse -> " world"
            rs.enqueue('event: stream\n');
            rs.enqueue('data: " world"\n\n');

            rs.close();
        });

        await waitFor(() => expect(onStream).toHaveBeenNthCalledWith(1, 'Hello'));
        await waitFor(() => expect(onStream).toHaveBeenNthCalledWith(2, 'Hello'));
        await waitFor(() => expect(onStream).toHaveBeenNthCalledWith(3, ' how'));
        await waitFor(() => expect(onStream).toHaveBeenNthCalledWith(4, ' world'));
    });

    it('supports CRLF as event and line separator', async () => {
        const rs = makeStream();
        const fetchSpy = vi
            .fn<typeof fetch>()
            .mockImplementation(() =>
                Promise.resolve(new Response(rs.stream, {headers: {'Content-Type': 'text/event-stream'}, status: 200}))
            );

        global.fetch = fetchSpy;

        const onStream = vi.fn();

        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        renderHook(() => useSSE(req, {eventHandlers: {stream: onStream}}));

        act(() => {
            // Use CRLF
            rs.enqueue('event: stream\r\n');
            rs.enqueue('data: line1\r\n');
            rs.enqueue('data: line2\r\n\r\n');

            // Mixed CRLF and LF just in case
            rs.enqueue('event: stream\n');
            rs.enqueue('data: line3\r\n\r\n');

            rs.close();
        });

        await waitFor(() => expect(onStream).toHaveBeenCalledWith('line1\nline2'));
        await waitFor(() => expect(onStream).toHaveBeenCalledWith('line3'));
    });

    it.each([
        ['numbers', ['The year ', '2026', ' costs ', '1.50', ' end.'], 'The year 2026 costs 1.50 end.'],
        ['empty quotes', ['const name = ', '""', ';'], 'const name = "";'],
        ['an escaped line break', ['join(', '"\\n"', ')'], 'join("\\n")'],
        ['a quoted word', ['Answer ', '"yes"', '.'], 'Answer "yes".'],
        ['an answer that is JSON text', ['{"text":"Hello"}'], '{"text":"Hello"}'],
        ['an answer that is nested JSON text', ['{"message":{"id":1}}'], '{"message":{"id":1}}'],
        ['pieces of JSON text', ['{"text"', ':', '"Hello"', '}'], '{"text":"Hello"}'],
    ])('keeps %s in streamed text', async (_, pieces, expected) => {
        const wire = pieces.map((piece) => `event:stream\ndata:${JSON.stringify(piece)}\n\n`).join('');

        global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(wire, {status: 200}));

        let text = '';

        const request: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        const eventHandlers = {
            stream: (data: unknown) => {
                text += extractStreamChunk(data);
            },
        };

        const {result} = renderHook(() => useSSE(request, {eventHandlers}));

        await waitFor(() => expect(result.current.connectionState).toBe('CLOSED'));

        expect(text).toBe(expected);
    });

    it('calls onClose after the server ends the stream', async () => {
        const rs = makeStream();

        global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(rs.stream, {status: 200}));

        const onClose = vi.fn();
        const onStream = vi.fn();

        const req: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/abc'};
        const {result} = renderHook(() => useSSE(req, {eventHandlers: {stream: onStream}, onClose}));

        act(() => {
            rs.enqueue('event: stream\n');
            rs.enqueue('data: "Hello"\n\n');
        });

        await waitFor(() => expect(onStream).toHaveBeenCalledWith('Hello'));

        expect(onClose).not.toHaveBeenCalled();

        act(() => {
            rs.close();
        });

        await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
        expect(result.current.connectionState).toBe('CLOSED');
    });

    it('does not call onClose when the response is not ok', async () => {
        global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, {status: 410}));

        const onClose = vi.fn();

        const req: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/abc'};
        const {result} = renderHook(() => useSSE(req, {onClose}));

        await waitFor(() => expect(result.current.connectionState).toBe('ERROR'));

        expect(result.current.error).toBe('HTTP 410');
        expect(onClose).not.toHaveBeenCalled();
    });

    it('resets the error at the start of each request so repeated identical failures are observable', async () => {
        const pendingResponses: Array<(response: Response) => void> = [];

        global.fetch = vi.fn<typeof fetch>().mockImplementation(
            () =>
                new Promise<Response>((resolve) => {
                    pendingResponses.push(resolve);
                })
        );

        const renderedErrors: Array<string | null> = [];

        const {rerender, result} = renderHook(
            ({request}: {request: SSERequestType}) => {
                const sseResult = useSSE(request);

                renderedErrors.push(sseResult.error);

                return sseResult;
            },
            {initialProps: {request: {init: {method: 'POST'}, url: '/job/resume/abc'}}}
        );

        await waitFor(() => expect(pendingResponses).toHaveLength(1));

        await act(async () => {
            pendingResponses[0](new Response(null, {status: 500}));
        });

        await waitFor(() => expect(result.current.error).toBe('HTTP 500'));

        expect(result.current.errorStatus).toBe(500);

        rerender({request: {init: {method: 'POST'}, url: '/job/resume/abc'}});

        await waitFor(() => expect(pendingResponses).toHaveLength(2));

        expect(result.current.error).toBeNull();
        expect(result.current.errorStatus).toBeNull();

        await act(async () => {
            pendingResponses[1](new Response(null, {status: 500}));
        });

        await waitFor(() => expect(result.current.error).toBe('HTTP 500'));

        expect(result.current.errorStatus).toBe(500);
        expect(
            renderedErrors.filter((renderedError, index) => index === 0 || renderedError !== renderedErrors[index - 1])
        ).toEqual([null, 'HTTP 500', null, 'HTTP 500']);
    });

    it('reports a null errorStatus when the request fails with a network error', async () => {
        global.fetch = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(new Response(null, {status: 409}))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'));

        const {rerender, result} = renderHook(({request}: {request: SSERequestType}) => useSSE(request), {
            initialProps: {request: {init: {method: 'POST'}, url: '/job/resume/abc'}},
        });

        await waitFor(() => expect(result.current.errorStatus).toBe(409));

        rerender({request: {init: {method: 'POST'}, url: '/job/resume/abc'}});

        await waitFor(() => expect(result.current.error).toBe('Connection error occurred'));

        expect(result.current.errorStatus).toBeNull();
        expect(result.current.connectionState).toBe('ERROR');
    });

    it('does not call onClose when the caller aborts the stream', async () => {
        const rs = makeStream();

        global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(rs.stream, {status: 200}));

        const onClose = vi.fn();

        const req: SSERequestType = {init: {method: 'GET'}, url: '/sse'};
        const {result} = renderHook(() => useSSE(req, {onClose}));

        await waitFor(() => expect(result.current.connectionState).toBe('CONNECTED'));

        act(() => {
            result.current.close();
        });

        await waitFor(() => expect(result.current.connectionState).toBe('CLOSED'));

        expect(onClose).not.toHaveBeenCalled();
    });
    it('does not let an earlier stream that ends after a newer request started close the newer stream', async () => {
        const firstStream = makeStream();
        const secondStream = makeStream();

        global.fetch = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(new Response(firstStream.stream, {status: 200}))
            .mockResolvedValueOnce(new Response(secondStream.stream, {status: 200}));

        const onClose = vi.fn();

        const firstRequest: SSERequestType = {init: {method: 'POST'}, url: '/workflow-tests'};
        const secondRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/abc'};

        const {rerender, result} = renderHook(({request}) => useSSE(request, {onClose}), {
            initialProps: {request: firstRequest},
        });

        await waitFor(() => expect(result.current.connectionState).toBe('CONNECTED'));

        act(() => {
            firstStream.close();

            rerender({request: secondRequest});
        });

        await waitFor(() => expect(global.fetch).toHaveBeenCalledTimes(2));
        await waitFor(() => expect(result.current.connectionState).toBe('CONNECTED'));

        expect(onClose).not.toHaveBeenCalled();
    });
    it('ignores the response of an earlier request that resolves after a newer request started', async () => {
        const secondStream = makeStream();

        let resolveFirstResponse: (response: Response) => void = () => {};

        global.fetch = vi
            .fn<typeof fetch>()
            .mockReturnValueOnce(
                new Promise<Response>((resolve) => {
                    resolveFirstResponse = resolve;
                })
            )
            .mockResolvedValueOnce(new Response(secondStream.stream, {status: 200}));

        const firstRequest: SSERequestType = {init: {method: 'POST'}, url: '/workflow-tests'};
        const secondRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/abc'};

        const {rerender, result} = renderHook(({request}) => useSSE(request), {
            initialProps: {request: firstRequest},
        });

        await waitFor(() => expect(global.fetch).toHaveBeenCalledTimes(1));

        rerender({request: secondRequest});

        await waitFor(() => expect(result.current.connectionState).toBe('CONNECTED'));

        await act(async () => {
            resolveFirstResponse(new Response(null, {status: 410}));
        });

        expect(result.current.connectionState).toBe('CONNECTED');
        expect(result.current.errorStatus).toBeNull();
    });

    it('reports the abort of a request whose fetch is cancelled by a newer request', async () => {
        const secondStream = makeStream();

        global.fetch = vi
            .fn<typeof fetch>()
            .mockImplementationOnce(
                (_input, init) =>
                    new Promise<Response>((_resolve, reject) => {
                        init?.signal?.addEventListener('abort', () =>
                            reject(new DOMException('The operation was aborted.', 'AbortError'))
                        );
                    })
            )
            .mockResolvedValueOnce(new Response(secondStream.stream, {status: 200}));

        const onRequestAbort = vi.fn();
        const onRequestError = vi.fn();
        const onRequestSuccess = vi.fn();

        const firstRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/first'};
        const secondRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/second'};

        const {rerender} = renderHook(
            ({request}) => useSSE(request, {onRequestAbort, onRequestError, onRequestSuccess}),
            {initialProps: {request: firstRequest}}
        );

        await waitFor(() => expect(global.fetch).toHaveBeenCalledTimes(1));

        rerender({request: secondRequest});

        await waitFor(() => expect(onRequestAbort).toHaveBeenCalledWith(firstRequest));
        await waitFor(() => expect(onRequestSuccess).toHaveBeenCalledWith(secondRequest));

        expect(onRequestError).not.toHaveBeenCalled();
    });

    it('reports the abort of a request whose response arrives after a newer request started', async () => {
        const secondStream = makeStream();

        let resolveFirstResponse: (response: Response) => void = () => {};

        global.fetch = vi
            .fn<typeof fetch>()
            .mockReturnValueOnce(
                new Promise<Response>((resolve) => {
                    resolveFirstResponse = resolve;
                })
            )
            .mockResolvedValueOnce(new Response(secondStream.stream, {status: 200}));

        const onRequestAbort = vi.fn();

        const firstRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/first'};
        const secondRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/second'};

        const {rerender} = renderHook(({request}) => useSSE(request, {onRequestAbort}), {
            initialProps: {request: firstRequest},
        });

        await waitFor(() => expect(global.fetch).toHaveBeenCalledTimes(1));

        rerender({request: secondRequest});

        await act(async () => {
            resolveFirstResponse(new Response(null, {status: 200}));
        });

        await waitFor(() => expect(onRequestAbort).toHaveBeenCalledWith(firstRequest));
    });

    it('passes the title of a 403 problem to the error callback', async () => {
        global.fetch = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(new Response(JSON.stringify({title: 'Not allowed'}), {status: 403}))
            .mockResolvedValueOnce(new Response('denied', {status: 403}));

        const onRequestError = vi.fn();

        const firstRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/first'};
        const secondRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/second'};

        const {rerender} = renderHook(({request}) => useSSE(request, {onRequestError}), {
            initialProps: {request: firstRequest},
        });

        await waitFor(() => expect(onRequestError).toHaveBeenCalledWith(403, firstRequest, {title: 'Not allowed'}));

        rerender({request: secondRequest});

        await waitFor(() => expect(onRequestError).toHaveBeenCalledWith(403, secondRequest, null));
    });

    it('reports the abort of a request whose 403 problem arrives after a newer request started', async () => {
        const secondStream = makeStream();

        let resolveProblem: (problem: unknown) => void = () => {};

        const refusedResponse = new Response('{}', {status: 403});

        const clonedResponse = new Response('{}', {status: 403});

        const readProblemSpy = vi.spyOn(clonedResponse, 'json').mockReturnValue(
            new Promise((resolve) => {
                resolveProblem = resolve;
            })
        );

        vi.spyOn(refusedResponse, 'clone').mockReturnValue(clonedResponse);

        global.fetch = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(refusedResponse)
            .mockResolvedValueOnce(new Response(secondStream.stream, {status: 200}));

        const onRequestAbort = vi.fn();
        const onRequestError = vi.fn();

        const firstRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/first'};
        const secondRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/second'};

        const {rerender} = renderHook(({request}) => useSSE(request, {onRequestAbort, onRequestError}), {
            initialProps: {request: firstRequest},
        });

        await waitFor(() => expect(readProblemSpy).toHaveBeenCalled());

        rerender({request: secondRequest});

        await act(async () => {
            resolveProblem({title: 'Not allowed'});
        });

        await waitFor(() => expect(onRequestAbort).toHaveBeenCalledWith(firstRequest));

        expect(onRequestError).not.toHaveBeenCalled();
    });

    it('passes the request to the success and error callbacks', async () => {
        const rs = makeStream();

        global.fetch = vi
            .fn<typeof fetch>()
            .mockResolvedValueOnce(new Response(null, {status: 410}))
            .mockResolvedValueOnce(new Response(rs.stream, {status: 200}));

        const onRequestError = vi.fn();
        const onRequestSuccess = vi.fn();

        const failingRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/gone'};
        const succeedingRequest: SSERequestType = {init: {method: 'POST'}, url: '/job/resume/live'};

        const {rerender} = renderHook(({request}) => useSSE(request, {onRequestError, onRequestSuccess}), {
            initialProps: {request: failingRequest},
        });

        await waitFor(() => expect(onRequestError).toHaveBeenCalledWith(410, failingRequest, null));

        rerender({request: succeedingRequest});

        await waitFor(() => expect(onRequestSuccess).toHaveBeenCalledWith(succeedingRequest));
    });

    it('passes the problem detail of a refused request to the error callback', async () => {
        const problemDetail = {detail: 'Not yours.', errorCode: 'TEST_RUN_OWNER_REQUIRED'};

        global.fetch = vi
            .fn<typeof fetch>()
            .mockResolvedValue(new Response(JSON.stringify(problemDetail), {status: 403}));

        const onRequestError = vi.fn();
        const request: SSERequestType = {init: {method: 'POST'}, url: '/workflow-tests/1/resume'};

        renderHook(() => useSSE(request, {onRequestError}));

        await waitFor(() => expect(onRequestError).toHaveBeenCalledExactlyOnceWith(403, request, problemDetail));
    });

    it('drops an event that was read but not yet handled when the stream is closed', async () => {
        const request = {url: '/events'};
        const stream = makeStream();
        const text = vi.fn();

        global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(stream.stream, {status: 200}));

        const {result} = renderHook(() => useSSE(request, {eventHandlers: {text}}));

        await waitFor(() => expect(result.current.connectionState).toBe('CONNECTED'));

        await act(async () => {
            stream.enqueue('event: text\ndata: "Late"\n\n');

            result.current.close();
        });

        expect(text).not.toHaveBeenCalled();
    });

    describe('with a request that must not be lost before its start', () => {
        const renderAbandonable = () => {
            const eventHandlers = {start: vi.fn(), stream: vi.fn()};
            const onAbandonedStart = vi.fn();
            const onClose = vi.fn();
            const onRequestError = vi.fn();
            const request: SSERequestType = {init: {method: 'POST'}, onAbandonedStart, url: '/workflow-tests'};

            const view = renderHook(
                ({request}: {request: SSERequestType}) => useSSE(request, {eventHandlers, onClose, onRequestError}),
                {initialProps: {request} as {request: SSERequestType}}
            );

            return {...view, eventHandlers, onAbandonedStart, onClose, onRequestError};
        };

        const getSignal = () => vi.mocked(global.fetch).mock.calls[0][1]!.signal!;

        it('hands the start to the request and closes the stream when it was dropped before the response', async () => {
            const stream = makeStream();

            let resolveResponse: (response: Response) => void = () => {};

            global.fetch = vi.fn<typeof fetch>().mockReturnValue(
                new Promise<Response>((resolve) => {
                    resolveResponse = resolve;
                })
            );

            const {eventHandlers, onAbandonedStart, unmount} = renderAbandonable();

            unmount();

            expect(getSignal().aborted).toBe(false);

            resolveResponse(new Response(stream.stream, {status: 200}));

            stream.enqueue('event: start\ndata: {"jobId":"1"}\n\nevent: stream\ndata: "Late"\n\n');
            stream.enqueue('event: start\ndata: {"jobId":"1"}\n\n');

            await waitFor(() => expect(getSignal().aborted).toBe(true));

            expect(onAbandonedStart).toHaveBeenCalledExactlyOnceWith({jobId: '1'});
            expect(eventHandlers.start).not.toHaveBeenCalled();
            expect(eventHandlers.stream).not.toHaveBeenCalled();
        });

        it('aborts the stream when it is dropped after the start', async () => {
            const stream = makeStream();

            global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(stream.stream, {status: 200}));

            const {eventHandlers, onAbandonedStart, unmount} = renderAbandonable();

            act(() => stream.enqueue('event: start\ndata: {"jobId":"1"}\n\n'));

            await waitFor(() => expect(eventHandlers.start).toHaveBeenCalledExactlyOnceWith({jobId: '1'}));

            unmount();

            expect(getSignal().aborted).toBe(true);
            expect(onAbandonedStart).not.toHaveBeenCalled();
        });

        it('hands over a start that arrives before the dropped request is replaced', async () => {
            const stream = makeStream();

            global.fetch = vi.fn<typeof fetch>().mockResolvedValue(new Response(stream.stream, {status: 200}));

            const {eventHandlers, onAbandonedStart, result} = renderAbandonable();

            await waitFor(() => expect(result.current.connectionState).toBe('CONNECTED'));

            act(() => result.current.close());

            expect(getSignal().aborted).toBe(false);

            stream.enqueue('event: start\ndata: {"jobId":"1"}\n\n');

            await waitFor(() => expect(onAbandonedStart).toHaveBeenCalledExactlyOnceWith({jobId: '1'}));

            expect(eventHandlers.start).not.toHaveBeenCalled();
        });

        it.each([
            ['is refused', () => Promise.resolve(new Response(null, {status: 500}))],
            ['fails', () => Promise.reject(new TypeError('Failed to fetch'))],
            ['closes', () => Promise.resolve(new Response('event: error\ndata: "No connection"\n\n'))],
        ])('reports nothing when a dropped request %s without a start', async (_, respond) => {
            let settle: () => void = () => {};

            const settled = new Promise<void>((resolve) => {
                settle = resolve;
            });

            global.fetch = vi.fn<typeof fetch>().mockReturnValue(settled.then(respond));

            const {onAbandonedStart, onClose, onRequestError, rerender, result} = renderAbandonable();

            const {close} = result.current;

            rerender({request: null});

            act(() => close());

            expect(getSignal().aborted).toBe(false);

            await act(async () => settle());

            await waitFor(() => {
                act(() => close());

                expect(getSignal().aborted).toBe(true);
            });

            expect(onAbandonedStart).not.toHaveBeenCalled();
            expect(onClose).not.toHaveBeenCalled();
            expect(onRequestError).not.toHaveBeenCalled();
            expect(result.current).toMatchObject({connectionState: 'CLOSED', error: null});
        });
    });
});
