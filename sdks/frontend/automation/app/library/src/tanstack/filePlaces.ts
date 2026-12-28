import {BytechefAppError} from '../core/errors';

export const IDLE_READ_TIME_MS = 20_000;

export const READ_TIME_MS = 120_000;

const PIECE_BYTES = 65_536;

export interface FilePlaceLimitsI {
    all: number;
    person: number;
    /** For all visitors together, who cannot be told apart. */
    visitors: number;
}

export interface FilePlacesI {
    /** Takes a place and resolves with the function that gives it back, or with undefined when none is free. */
    take(personId: number | undefined): (() => void) | undefined;
}

export interface ReadPlaceI {
    release(): void;
    /** Aborted when the browser goes away or the time for the read is over. */
    signal: AbortSignal;
}

export function createFilePlaces({all, person, visitors}: FilePlaceLimitsI): FilePlacesI {
    const takenByPerson = new Map<number | undefined, number>();
    let taken = 0;

    return {
        take(personId) {
            const takenPlaces = takenByPerson.get(personId) ?? 0;

            if (taken >= all || takenPlaces >= (personId === undefined ? visitors : person)) {
                return undefined;
            }

            let isTaken = true;

            taken += 1;
            takenByPerson.set(personId, takenPlaces + 1);

            return () => {
                if (!isTaken) {
                    return;
                }

                isTaken = false;
                taken -= 1;

                const remainingPlaces = (takenByPerson.get(personId) ?? 0) - 1;

                if (remainingPlaces > 0) {
                    takenByPerson.set(personId, remainingPlaces);
                } else {
                    takenByPerson.delete(personId);
                }
            };
        },
    };
}

/** Keeps a place for a read for at most two minutes, and no longer than the browser waits. */
export function holdReadPlace(free: () => void, requestSignal: AbortSignal): ReadPlaceI {
    const controller = new AbortController();
    const end = () => controller.abort();
    const timeout = setTimeout(
        () => controller.abort(new BytechefAppError('TIMEOUT', `The file was not read within ${READ_TIME_MS} ms`)),
        READ_TIME_MS
    );

    const release = () => {
        clearTimeout(timeout);
        requestSignal.removeEventListener('abort', end);
        free();
    };

    controller.signal.addEventListener('abort', release, {once: true});
    requestSignal.addEventListener('abort', end, {once: true});

    if (requestSignal.aborted) {
        end();
    }

    return {release, signal: controller.signal};
}

/** Hands the bytes out piece by piece, as fast as they are taken, and gives the place back at the end. */
export function streamFile(bytes: Uint8Array, {release, signal}: ReadPlaceI): ReadableStream<Uint8Array> {
    let remaining = bytes;
    let idleTimeout: ReturnType<typeof setTimeout> | undefined;
    let fail: () => void = () => undefined;

    const finish = () => {
        remaining = new Uint8Array();

        clearTimeout(idleTimeout);
        signal.removeEventListener('abort', fail);
        release();
    };

    return new ReadableStream<Uint8Array>(
        {
            cancel: finish,
            pull(controller) {
                clearTimeout(idleTimeout);

                if (remaining.byteLength > 0) {
                    controller.enqueue(remaining.slice(0, PIECE_BYTES));

                    remaining = remaining.subarray(PIECE_BYTES);
                }

                if (remaining.byteLength === 0) {
                    finish();
                    controller.close();
                } else {
                    idleTimeout = setTimeout(fail, IDLE_READ_TIME_MS);
                }
            },
            start(controller) {
                fail = () => {
                    finish();
                    controller.error(new Error('The file was not taken in time'));
                };

                if (signal.aborted) {
                    fail();
                } else {
                    signal.addEventListener('abort', fail, {once: true});

                    idleTimeout = setTimeout(fail, IDLE_READ_TIME_MS);
                }
            },
        },
        {highWaterMark: 0}
    );
}
