import {setFlagsFromString} from 'node:v8';
import {runInNewContext} from 'node:vm';

import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {BODY_TIME_MS, readRequestBody} from './requestBody';

interface BodyOptionsI {
    headers?: Record<string, string>;
    signal?: AbortSignal;
}

function requestWith(body: ReadableStream<Uint8Array> | null, {headers, signal}: BodyOptionsI = {}): Request {
    return new Request('https://crm.example.com/', {
        body,
        duplex: 'half',
        headers,
        method: 'POST',
        signal,
    } as RequestInit);
}

function streamOf(pieces: string[], onCancel: () => void = () => undefined, isEnded = true) {
    const encoder = new TextEncoder();
    const remaining = [...pieces];

    return new ReadableStream<Uint8Array>({
        cancel: onCancel,
        pull(controller) {
            const piece = remaining.shift();

            if (piece !== undefined) {
                controller.enqueue(encoder.encode(piece));
            } else if (isEnded) {
                controller.close();
            } else {
                return new Promise(() => undefined);
            }
        },
    });
}

function failingBody(error: Error): ReadableStream<Uint8Array> {
    return new ReadableStream<Uint8Array>({
        pull() {
            throw error;
        },
    });
}

const MEGABYTE = 1024 * 1024;

setFlagsFromString('--expose-gc');

const collectGarbage = runInNewContext('gc') as () => void;

function usedMemory(): number {
    collectGarbage();

    const {arrayBuffers, heapUsed} = process.memoryUsage();

    return arrayBuffers + heapUsed;
}

describe('readRequestBody', () => {
    beforeEach(() => {
        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('resolves with a body of exactly the limit and leaves no timer', async () => {
        const body = await readRequestBody(requestWith(streamOf(['abc', 'de'])), 5);

        expect(await body.text()).toBe('abcde');
        expect(vi.getTimerCount()).toBe(0);
    });

    it('keeps the order of the bytes when the buffer grows', async () => {
        const piece = Uint8Array.from({length: 50_000}, (_value, index) => index % 251);
        let sent = 0;

        const body = new ReadableStream<Uint8Array>({
            pull(controller) {
                sent += 1;

                controller.enqueue(piece);

                if (sent === 5) {
                    controller.close();
                }
            },
        });

        const received = new Uint8Array(await (await readRequestBody(requestWith(body), 250_000)).arrayBuffer());

        expect(received).toHaveLength(250_000);
        expect(received.every((byte, index) => byte === (index % 50_000) % 251)).toBe(true);
    });

    it('needs no more memory for a body in 300 000 pieces of one byte than for its bytes', async () => {
        const pieces = 300_000;
        let sent = 0;
        let memoryAtEnd = 0;

        const body = new ReadableStream<Uint8Array>(
            {
                pull(controller) {
                    if (sent === pieces) {
                        memoryAtEnd = usedMemory();

                        controller.close();
                    } else {
                        sent += 1;

                        controller.enqueue(new Uint8Array([sent % 256]));
                    }
                },
            },
            {highWaterMark: 0}
        );
        const memoryAtStart = usedMemory();
        const received = await readRequestBody(requestWith(body), 10 * MEGABYTE);

        expect(received.size).toBe(pieces);
        expect(memoryAtEnd - memoryAtStart).toBeLessThan(5 * MEGABYTE);
    });

    it('takes no memory for bytes that were only announced', async () => {
        const controller = new AbortController();
        const memoryAtStart = usedMemory();
        const reading = readRequestBody(
            requestWith(streamOf(['abc'], undefined, false), {
                headers: {'content-length': String(100 * MEGABYTE)},
                signal: controller.signal,
            }),
            100 * MEGABYTE
        );

        await new Promise((resolve) => setImmediate(resolve));

        expect(usedMemory() - memoryAtStart).toBeLessThan(5 * MEGABYTE);

        controller.abort();

        await expect(reading).rejects.toMatchObject({failure: 'NOT_RECEIVED'});
    });

    it('resolves with nothing for a request without a body', async () => {
        expect((await readRequestBody(requestWith(null), 5)).size).toBe(0);
    });

    it('stops at the first byte above the limit', async () => {
        const onCancel = vi.fn();

        await expect(readRequestBody(requestWith(streamOf(['abc', 'def'], onCancel, false)), 5)).rejects.toMatchObject({
            failure: 'TOO_LARGE',
        });
        expect(onCancel).toHaveBeenCalledOnce();
        expect(vi.getTimerCount()).toBe(0);
    });

    it('does not touch a body that announces too much', async () => {
        const request = requestWith(streamOf(['abc']), {headers: {'content-length': '6'}});

        await expect(readRequestBody(request, 5)).rejects.toMatchObject({failure: 'TOO_LARGE'});
        expect(request.bodyUsed).toBe(false);
    });

    it.each(['2', '4'])('refuses 3 bytes that were announced as %s', async (contentLength) => {
        const request = requestWith(streamOf(['abc']), {headers: {'content-length': contentLength}});

        await expect(readRequestBody(request, 5)).rejects.toMatchObject({failure: 'NOT_RECEIVED'});
    });

    it('gives up a body that takes longer than two minutes', async () => {
        const onCancel = vi.fn();
        const reading = readRequestBody(requestWith(streamOf(['abc'], onCancel, false)), 5);
        const settled = vi.fn();

        reading.catch(settled);

        await vi.advanceTimersByTimeAsync(BODY_TIME_MS - 1);

        expect(settled).not.toHaveBeenCalled();

        await vi.advanceTimersByTimeAsync(1);

        await expect(reading).rejects.toMatchObject({failure: 'NOT_RECEIVED'});
        expect(onCancel).toHaveBeenCalledOnce();
    });

    it('gives up when the browser goes away or its connection breaks', async () => {
        const controller = new AbortController();
        const reading = readRequestBody(
            requestWith(streamOf(['abc'], undefined, false), {signal: controller.signal}),
            5
        );

        controller.abort();

        await expect(reading).rejects.toMatchObject({failure: 'NOT_RECEIVED'});

        const reset = Object.assign(new Error('aborted'), {code: 'ECONNRESET'});

        await expect(readRequestBody(requestWith(failingBody(reset)), 5)).rejects.toMatchObject({
            cause: reset,
            failure: 'NOT_RECEIVED',
        });
        expect(vi.getTimerCount()).toBe(0);
    });

    it('calls a body too large that the server of the host refuses with 413', async () => {
        const refusal = Object.assign(new Error('too large'), {code: 'ERR_BODY_TOO_LARGE', status: 413});

        await expect(readRequestBody(requestWith(failingBody(refusal)), 5)).rejects.toMatchObject({
            cause: refusal,
            failure: 'TOO_LARGE',
        });
    });
});
