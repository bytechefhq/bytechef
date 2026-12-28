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

        const broken = new ReadableStream<Uint8Array>({
            pull() {
                throw new Error('reset');
            },
        });

        await expect(readRequestBody(requestWith(broken), 5)).rejects.toMatchObject({failure: 'NOT_RECEIVED'});
        expect(vi.getTimerCount()).toBe(0);
    });
});
