import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {createFilePlaces, holdReadPlace, IDLE_READ_TIME_MS, READ_TIME_MS, streamFile} from './filePlaces';

const PIECE_BYTES = 65_536;

const LIMITS = {all: 20, person: 4, visitors: 12};

describe('createFilePlaces', () => {
    it('limits each person', () => {
        const places = createFilePlaces(LIMITS);
        const releases = [1, 2, 3, 4].map(() => places.take(7));

        expect(releases.every((release) => release !== undefined)).toBe(true);
        expect(places.take(7)).toBeUndefined();
        expect(places.take(8)).toBeDefined();

        releases[0]!();

        expect(places.take(7)).toBeDefined();
        expect(places.take(7)).toBeUndefined();
    });

    it('limits everybody together', () => {
        const places = createFilePlaces(LIMITS);

        for (let index = 0; index < 20; index++) {
            expect(places.take(index)).toBeDefined();
        }

        expect(places.take(20)).toBeUndefined();
        expect(places.take(undefined)).toBeUndefined();
    });

    it('leaves places for people who are signed in when visitors took all of theirs', () => {
        const places = createFilePlaces(LIMITS);

        for (let index = 0; index < 12; index++) {
            expect(places.take(undefined)).toBeDefined();
        }

        expect(places.take(undefined)).toBeUndefined();
        expect(places.take(1)).toBeDefined();
    });

    it('counts a place that is given back twice once', () => {
        const places = createFilePlaces({all: 2, person: 2, visitors: 0});
        const release = places.take(1)!;

        places.take(1);

        release();
        release();

        expect(places.take(1)).toBeDefined();
        expect(places.take(1)).toBeUndefined();
    });
});

describe('holdReadPlace', () => {
    beforeEach(() => {
        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('ends a read with TIMEOUT after two minutes', () => {
        const free = vi.fn<() => void>();
        const {signal} = holdReadPlace(free, new AbortController().signal);

        vi.advanceTimersByTime(READ_TIME_MS);

        expect(signal.reason).toMatchObject({code: 'TIMEOUT'});
        expect(free).toHaveBeenCalledOnce();
    });

    it('does not call a browser that goes away a timeout', () => {
        const controller = new AbortController();
        const {signal} = holdReadPlace(vi.fn<() => void>(), controller.signal);

        controller.abort();

        expect(signal.aborted).toBe(true);
        expect(signal.reason).not.toHaveProperty('code', 'TIMEOUT');
    });
});

describe('streamFile', () => {
    const FILE = new Uint8Array(PIECE_BYTES * 20 + 5).map((_byte, index) => index % 251);

    let free: ReturnType<typeof vi.fn<() => void>>;

    beforeEach(() => {
        free = vi.fn<() => void>();

        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});
    });

    afterEach(() => {
        expect(vi.getTimerCount()).toBe(0);

        vi.useRealTimers();
    });

    function open(bytes: Uint8Array, requestSignal = new AbortController().signal) {
        return streamFile(bytes, holdReadPlace(free, requestSignal)).getReader();
    }

    it('hands out every byte and gives the place back with the last piece', async () => {
        const reader = open(FILE);
        const pieces: Uint8Array[] = [];

        for (let index = 0; index < 20; index++) {
            pieces.push((await reader.read()).value!);
        }

        expect(free).not.toHaveBeenCalled();

        pieces.push((await reader.read()).value!);

        expect(free).toHaveBeenCalled();
        expect((await reader.read()).done).toBe(true);
        expect(Buffer.concat(pieces).equals(FILE)).toBe(true);
    });

    it('gives the place of an empty file back', async () => {
        expect((await open(new Uint8Array()).read()).done).toBe(true);
        expect(free).toHaveBeenCalled();
    });

    it('gives the place back when the browser stops reading', async () => {
        const reader = open(FILE);

        await reader.read();
        await reader.cancel();

        expect(free).toHaveBeenCalled();
    });

    it('gives the place back when the browser goes away', async () => {
        const controller = new AbortController();
        const reader = open(FILE, controller.signal);

        await reader.read();

        controller.abort();

        expect(free).toHaveBeenCalled();
        await expect(reader.read()).rejects.toThrow();
    });

    it.each([0, 2])('gives the place back 20 seconds after piece %s was the last one taken', async (count) => {
        const reader = open(FILE);

        for (let index = 0; index < count; index++) {
            await reader.read();
        }

        vi.advanceTimersByTime(IDLE_READ_TIME_MS - 1);

        expect(free).not.toHaveBeenCalled();

        vi.advanceTimersByTime(1);

        expect(free).toHaveBeenCalled();
        await expect(reader.read()).rejects.toThrow();
    });

    it('gives the place back after two minutes to a reader that takes a piece every 10 seconds', async () => {
        const reader = open(FILE);

        for (let time = 10_000; time < READ_TIME_MS; time += 10_000) {
            vi.advanceTimersByTime(10_000);

            expect((await reader.read()).done).toBe(false);
        }

        expect(free).not.toHaveBeenCalled();

        vi.advanceTimersByTime(10_000);

        expect(free).toHaveBeenCalled();
        await expect(reader.read()).rejects.toThrow();
    });
});
