import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {wait} from './turns';

describe('wait', () => {
    const reason = new Error('Canceled');

    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('rejects at once, without a timer, when the signal is aborted already', async () => {
        const reject = vi.fn();

        wait(60_000, AbortSignal.abort(reason)).catch(reject);

        await vi.advanceTimersByTimeAsync(0);

        expect(reject).toHaveBeenCalledExactlyOnceWith(reason);
        expect(vi.getTimerCount()).toBe(0);
    });

    it('rejects at an abort and ends by itself after the time', async () => {
        const abortController = new AbortController();
        const reject = vi.fn();
        const resolve = vi.fn();

        wait(1000, abortController.signal).catch(reject);
        wait(1000, new AbortController().signal).then(resolve);

        await vi.advanceTimersByTimeAsync(999);

        abortController.abort(reason);

        await vi.advanceTimersByTimeAsync(0);

        expect(reject).toHaveBeenCalledExactlyOnceWith(reason);
        expect(resolve).not.toHaveBeenCalled();

        await vi.advanceTimersByTimeAsync(1);

        expect(resolve).toHaveBeenCalledOnce();
    });
});
