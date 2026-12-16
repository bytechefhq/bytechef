import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type HeartbeatI, createHeartbeat} from '../heartbeat';

describe('createHeartbeat', () => {
    let heartbeat: HeartbeatI;
    let isHidden: boolean;
    let isAnswering: boolean;
    let onSilence: ReturnType<typeof vi.fn<() => void>>;
    let pings: number[];
    let skippedTime: number;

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

    it('reports a pause of the viewer itself, as where the frame shares its thread', () => {
        vi.advanceTimersByTime(3000);

        skippedTime += 8000;

        vi.advanceTimersByTime(1000);

        expect(onSilence).toHaveBeenCalledTimes(1);
    });

    it('takes a very long pause as the computer sleeping', () => {
        skippedTime += 3_600_000;

        vi.advanceTimersByTime(20_000);

        expect(onSilence).not.toHaveBeenCalled();
    });

    it('asks nothing after it is stopped', () => {
        heartbeat.stop();

        isAnswering = false;

        vi.advanceTimersByTime(20_000);

        expect(onSilence).not.toHaveBeenCalled();
        expect(pings.length).toBeLessThanOrEqual(1);
    });
});
