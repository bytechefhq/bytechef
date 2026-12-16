import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type HeartbeatI, createHeartbeat} from '../heartbeat';

describe('createHeartbeat', () => {
    let heartbeat: HeartbeatI;
    let isHidden: boolean;
    let isAnswering: boolean;
    let onSilence: ReturnType<typeof vi.fn<() => void>>;
    let pings: number[];
    let skippedTime: number;

    const setHidden = (value: boolean) => {
        isHidden = value;

        document.dispatchEvent(new Event('visibilitychange'));
    };

    beforeEach(() => {
        vi.useFakeTimers();

        isAnswering = true;
        isHidden = false;
        onSilence = vi.fn();
        pings = [];
        skippedTime = 0;

        heartbeat = createHeartbeat({
            getTime: () => performance.now() + skippedTime,
            isHidden: () => isHidden,
            onSilence,
            sendPing: (sequence) => {
                pings.push(sequence);

                if (isAnswering) {
                    setTimeout(() => heartbeat.receive(sequence), 300);
                }
            },
        });

        heartbeat.start();
    });

    afterEach(() => {
        heartbeat.stop();

        vi.useRealTimers();
    });

    it('keeps asking a frame that answers', () => {
        vi.advanceTimersByTime(60_000);

        expect(pings.length).toBeGreaterThanOrEqual(20);
        expect(new Set(pings).size).toBe(pings.length);
        expect(onSilence).not.toHaveBeenCalled();
    });

    it('reports a frame that stops answering after more than five seconds, once', () => {
        vi.advanceTimersByTime(3000);

        isAnswering = false;

        vi.advanceTimersByTime(5000);

        expect(onSilence).not.toHaveBeenCalled();

        vi.advanceTimersByTime(3000);

        expect(onSilence).toHaveBeenCalledTimes(1);

        vi.advanceTimersByTime(30_000);

        expect(onSilence).toHaveBeenCalledTimes(1);
    });

    it('does not count answers it did not ask for', () => {
        isAnswering = false;

        for (let elapsed = 0; elapsed < 10_000; elapsed += 100) {
            vi.advanceTimersByTime(100);

            heartbeat.receive(-1);
            heartbeat.receive('1');
            heartbeat.receive(pings.length + 5);
        }

        expect(onSilence).toHaveBeenCalledTimes(1);
    });

    it('does not judge a page that is hidden', () => {
        isAnswering = false;
        isHidden = true;

        vi.advanceTimersByTime(60_000);

        expect(onSilence).not.toHaveBeenCalled();
    });

    it.each([1500, 3000, 8000, 59_000, 3_600_000])(
        'keeps an app that answers after the viewer itself paused for %i ms',
        (pause) => {
            vi.advanceTimersByTime(3000);

            for (let count = 0; count < 3; count++) {
                skippedTime += pause;

                vi.advanceTimersByTime(4000);
            }

            expect(onSilence).not.toHaveBeenCalled();
        }
    );

    it('judges only the answer to a new ping after a pause', () => {
        isAnswering = false;

        vi.advanceTimersByTime(4000);

        const pingCount = pings.length;

        skippedTime += 8000;

        vi.advanceTimersByTime(1000);

        expect(pings).toHaveLength(pingCount + 1);

        vi.advanceTimersByTime(5000);

        expect(onSilence).not.toHaveBeenCalled();

        vi.advanceTimersByTime(1000);

        expect(onSilence).toHaveBeenCalledTimes(1);
    });

    it('does not take the answer to an old ping for the answer to the new one', () => {
        isAnswering = false;

        vi.advanceTimersByTime(1000);

        const [oldPing] = pings;

        skippedTime += 8000;

        vi.advanceTimersByTime(1000);

        heartbeat.receive(oldPing);

        vi.advanceTimersByTime(7000);

        expect(onSilence).toHaveBeenCalledTimes(1);
    });

    it('asks at once when the page is shown again and keeps an app that answers', () => {
        vi.advanceTimersByTime(3000);

        setHidden(true);

        skippedTime += 400_000;

        const pingCount = pings.length;

        setHidden(false);

        expect(pings).toHaveLength(pingCount + 1);

        vi.advanceTimersByTime(20_000);

        expect(onSilence).not.toHaveBeenCalled();
    });

    it('reports a frame that does not answer after the page is shown again', () => {
        vi.advanceTimersByTime(3000);

        setHidden(true);

        isAnswering = false;

        vi.advanceTimersByTime(60_000);

        setHidden(false);

        vi.advanceTimersByTime(5000);

        expect(onSilence).not.toHaveBeenCalled();

        vi.advanceTimersByTime(2000);

        expect(onSilence).toHaveBeenCalledTimes(1);
    });

    it('asks nothing after it is stopped', () => {
        heartbeat.stop();

        isAnswering = false;

        setHidden(true);
        setHidden(false);

        vi.advanceTimersByTime(20_000);

        expect(onSilence).not.toHaveBeenCalled();
        expect(pings.length).toBeLessThanOrEqual(1);
    });
});
