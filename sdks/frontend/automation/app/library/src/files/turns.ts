export interface StartWindowI {
    getWaitTime(): number;
    take(): void;
}

export interface TurnsI {
    getWaitingCount(): number;
    run<ValueType>(action: () => Promise<ValueType>, signal: AbortSignal): Promise<ValueType>;
}

const WINDOW_TIME = 1000;

export function createStartWindow(startsPerSecond: number): StartWindowI {
    let startTimes: number[] = [];

    return {
        getWaitTime: () => {
            const now = performance.now();

            startTimes = startTimes.filter((startTime) => now - startTime < WINDOW_TIME);

            const [firstStartTime = now] = startTimes;

            return startTimes.length >= startsPerSecond ? firstStartTime + WINDOW_TIME - now : 0;
        },
        take: () => {
            startTimes.push(performance.now());
        },
    };
}

export function createTurns(): TurnsI {
    const waitingStarts = new Set<() => void>();

    let isBusy = false;

    const takeTurn = (signal: AbortSignal) =>
        new Promise<void>((resolve, reject) => {
            const start = () => {
                signal.removeEventListener('abort', cancel);

                waitingStarts.delete(start);

                resolve();
            };

            const cancel = () => {
                waitingStarts.delete(start);

                reject(signal.reason);
            };

            waitingStarts.add(start);

            signal.addEventListener('abort', cancel, {once: true});
        });

    const endTurn = () => {
        const [startNext] = waitingStarts;

        if (startNext) {
            startNext();
        } else {
            isBusy = false;
        }
    };

    return {
        getWaitingCount: () => waitingStarts.size,
        run: async (action, signal) => {
            signal.throwIfAborted();

            if (isBusy) {
                await takeTurn(signal);
            }

            isBusy = true;

            try {
                signal.throwIfAborted();

                return await action();
            } finally {
                endTurn();
            }
        },
    };
}

export function untilAborted<ValueType>(value: Promise<ValueType>, signal: AbortSignal): Promise<ValueType> {
    return new Promise((resolve, reject) => {
        const cancel = () => reject(signal.reason);

        if (signal.aborted) {
            cancel();
        }

        signal.addEventListener('abort', cancel, {once: true});

        value.then(resolve, reject).finally(() => signal.removeEventListener('abort', cancel));
    });
}

export function wait(time: number, signal: AbortSignal): Promise<void> {
    return new Promise((resolve, reject) => {
        signal.throwIfAborted();

        const cancel = () => {
            clearTimeout(timeoutId);

            reject(signal.reason);
        };

        const timeoutId = setTimeout(() => {
            signal.removeEventListener('abort', cancel);

            resolve();
        }, time);

        signal.addEventListener('abort', cancel, {once: true});
    });
}
