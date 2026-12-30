import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {limitChatRequests} from '../chatLimit';

describe('limitChatRequests', () => {
    let receive: (request: number) => void;
    let sent: number[];

    beforeEach(() => {
        vi.useFakeTimers();

        sent = [];
        receive = limitChatRequests((request) => sent.push(request));
    });

    afterEach(() => vi.useRealTimers());

    it('sends the last request later when there are too many', () => {
        for (let request = 1; request <= 15; request++) {
            receive(request);
        }

        expect(sent).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10]);

        vi.advanceTimersByTime(9_999);

        expect(sent).toHaveLength(10);

        vi.advanceTimersByTime(2);

        expect(sent.slice(10)).toEqual([15]);

        vi.advanceTimersByTime(60_000);

        expect(sent).toHaveLength(11);
    });

    it('never sends more than ten in ten seconds', () => {
        for (let request = 1; request <= 100; request++) {
            receive(request);

            vi.advanceTimersByTime(100);
        }

        vi.advanceTimersByTime(20_000);

        expect(sent.length).toBeLessThanOrEqual(20);
        expect(sent.at(-1)).toBe(100);
    });
});
