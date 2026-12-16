import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {UiMessageI} from '../protocol';

describe('operationQueue', () => {
    let messages: UiMessageI[];
    let queue: typeof import('../operationQueue');

    beforeEach(async () => {
        vi.useFakeTimers();
        vi.resetModules();

        messages = [];

        vi.spyOn(self, 'postMessage').mockImplementation((message: unknown) => {
            messages.push(message as UiMessageI);
        });

        queue = await import('../operationQueue');
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    it('sends the first change at once', () => {
        queue.queueOperation(['createText', 1, 'Hello']);
        queue.sendOperations();

        expect(messages).toEqual([
            {acknowledgedSequence: 0, kind: 'ui', operations: [['createText', 1, 'Hello']], version: 1},
        ]);
    });

    it('sends nothing when there is nothing to say', () => {
        queue.sendOperations();

        expect(messages).toEqual([]);
    });

    it('acknowledges an event that changed nothing', () => {
        queue.acknowledgeEvent(5);
        queue.sendOperations();

        expect(messages).toEqual([{acknowledgedSequence: 5, kind: 'ui', operations: [], version: 1}]);
    });

    it('joins changes that go on quickly and loses none', () => {
        for (let index = 1; index <= 100; index++) {
            queue.queueOperation(['setText', 1, String(index)]);
            queue.acknowledgeEvent(index);
            queue.sendOperations();
        }

        expect(messages.length).toBeLessThan(20);

        vi.runAllTimers();

        expect(messages.at(-1)!.acknowledgedSequence).toBe(100);
        expect(messages.flatMap(({operations}) => operations.map(([, , text]) => text))).toEqual(
            Array.from({length: 100}, (_, index) => String(index + 1))
        );
    });

    it('stays below 50 messages in any second', () => {
        const sentAt: number[] = [];

        for (let millisecond = 0; millisecond < 5000; millisecond++) {
            queue.queueOperation(['setText', 1, String(millisecond)]);
            queue.sendOperations();

            vi.advanceTimersByTime(1);

            sentAt.push(...Array(messages.length - sentAt.length).fill(millisecond));
        }

        const counts = sentAt.map((start) => sentAt.filter((time) => time >= start && time < start + 1000).length);

        expect(Math.max(...counts)).toBeLessThan(50);
        expect(sentAt.length).toBeGreaterThan(150);
    });

    it('splits a large change and acknowledges the event only with the last part', () => {
        const count = queue.MAXIMUM_OPERATIONS_PER_MESSAGE * 2 + 1;

        for (let nodeId = 1; nodeId <= count; nodeId++) {
            queue.queueOperation(['createText', nodeId, 'cell']);
        }

        queue.acknowledgeEvent(3);
        queue.sendOperations();

        vi.runAllTimers();

        expect(messages.map(({acknowledgedSequence, operations}) => [acknowledgedSequence, operations.length])).toEqual(
            [
                [0, queue.MAXIMUM_OPERATIONS_PER_MESSAGE],
                [0, queue.MAXIMUM_OPERATIONS_PER_MESSAGE],
                [3, 1],
            ]
        );
        expect(messages.flatMap(({operations}) => operations.map(([, nodeId]) => nodeId))).toEqual(
            Array.from({length: count}, (_, index) => index + 1)
        );
    });
});
