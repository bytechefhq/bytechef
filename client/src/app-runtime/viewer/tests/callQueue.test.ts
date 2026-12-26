import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {createCallQueue} from '../callQueue';

import type {CallRequestI} from '../../worker/protocol';

const createCall = (index: number): CallRequestI => ({key: `table${index}`, method: 'list'});

describe('createCallQueue', () => {
    let finishCalls: (() => void)[];
    let onOverflow: () => void;
    let send: ReturnType<typeof vi.fn<(call: CallRequestI, signal: AbortSignal) => Promise<unknown>>>;

    const finishNext = async () => {
        finishCalls.shift()?.();

        await vi.advanceTimersByTimeAsync(0);
    };

    beforeEach(() => {
        vi.useFakeTimers();

        finishCalls = [];
        onOverflow = vi.fn();
        send = vi.fn((call) => new Promise((resolve) => finishCalls.push(() => resolve(call.key))));
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('runs at most four calls at the same time and starts the next when one ends', async () => {
        const queue = createCallQueue({onOverflow, send});

        const results = Array.from({length: 6}, (_, index) => queue.enqueue(createCall(index)));

        await vi.advanceTimersByTimeAsync(0);

        expect(send).toHaveBeenCalledTimes(4);

        await finishNext();

        expect(send).toHaveBeenCalledTimes(5);
        expect(await results[0]).toBe('table0');

        await finishNext();
        await finishNext();
        await finishNext();
        await finishNext();
        await finishNext();

        expect(await Promise.all(results)).toEqual(['table0', 'table1', 'table2', 'table3', 'table4', 'table5']);
        expect(onOverflow).not.toHaveBeenCalled();
    });

    it('starts at most 20 calls in a second, in order, without ending the app', async () => {
        send = vi.fn(async (call) => call.key);

        const queue = createCallQueue({onOverflow, send});

        const results = Array.from({length: 50}, (_, index) => queue.enqueue(createCall(index)));

        await vi.advanceTimersByTimeAsync(999);

        expect(send).toHaveBeenCalledTimes(20);

        await vi.advanceTimersByTimeAsync(1);

        expect(send).toHaveBeenCalledTimes(40);

        await vi.advanceTimersByTimeAsync(1000);

        expect(send).toHaveBeenCalledTimes(50);
        expect(await Promise.all(results)).toHaveLength(50);
        expect(send.mock.calls.map(([call]) => call.key)).toEqual(
            Array.from({length: 50}, (_, index) => `table${index}`)
        );
        expect(onOverflow).not.toHaveBeenCalled();
    });

    it('ends the app when more than 100 calls wait, and only then', async () => {
        const queue = createCallQueue({onOverflow, send});

        for (let index = 0; index < 104; index++) {
            void queue.enqueue(createCall(index)).catch(() => undefined);
        }

        await vi.advanceTimersByTimeAsync(0);

        expect(send).toHaveBeenCalledTimes(4);
        expect(onOverflow).not.toHaveBeenCalled();

        const refused = queue.enqueue(createCall(104));

        refused.catch(() => undefined);

        expect(onOverflow).toHaveBeenCalledTimes(1);
        await expect(refused).rejects.toThrow('The app is stopped.');

        void queue.enqueue(createCall(105)).catch(() => undefined);

        expect(onOverflow).toHaveBeenCalledTimes(1);

        await finishNext();

        expect(send).toHaveBeenCalledTimes(4);
    });

    it('passes the failure of a call on and goes on', async () => {
        send = vi.fn().mockRejectedValueOnce(new Error('Refused')).mockResolvedValue('done');

        const queue = createCallQueue({concurrency: 1, onOverflow, send});

        const failed = queue.enqueue(createCall(0));
        const done = queue.enqueue(createCall(1));

        await expect(failed).rejects.toThrow('Refused');

        await vi.advanceTimersByTimeAsync(0);

        expect(await done).toBe('done');
    });

    it('starts nothing more after it is stopped', async () => {
        const queue = createCallQueue({onOverflow, send});

        const results = Array.from({length: 6}, (_, index) => queue.enqueue(createCall(index)));

        results.forEach((result) => result.catch(() => undefined));

        await vi.advanceTimersByTimeAsync(0);

        queue.stop();

        await finishNext();

        expect(send).toHaveBeenCalledTimes(4);
        await expect(results[5]).rejects.toThrow('The app is stopped.');
    });

    it('tells the calls on their way that the app was stopped', () => {
        const queue = createCallQueue({onOverflow, send});

        void queue.enqueue(createCall(1));

        const [[, signal]] = send.mock.calls;

        expect(signal.aborted).toBe(false);

        queue.stop();

        expect(signal.aborted).toBe(true);
    });
});
