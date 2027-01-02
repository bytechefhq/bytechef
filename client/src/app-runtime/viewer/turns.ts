export interface TurnsI {
    getWaitingCount: () => number;
    run: <ValueType>(action: () => Promise<ValueType>, signal: AbortSignal) => Promise<ValueType>;
}

export function createTurns(): TurnsI {
    const waitingStarts: (() => void)[] = [];

    let isBusy = false;

    const takeTurn = (signal: AbortSignal) => {
        if (!isBusy) {
            isBusy = true;

            return;
        }

        return new Promise<void>((resolve, reject) => {
            const start = () => {
                signal.removeEventListener('abort', cancel);

                resolve();
            };

            const cancel = () => {
                waitingStarts.splice(waitingStarts.indexOf(start), 1);

                reject(signal.reason);
            };

            waitingStarts.push(start);

            signal.addEventListener('abort', cancel, {once: true});
        });
    };

    const endTurn = () => {
        const startNext = waitingStarts.shift();

        if (startNext) {
            startNext();
        } else {
            isBusy = false;
        }
    };

    return {
        getWaitingCount: () => waitingStarts.length,
        run: async (action, signal) => {
            signal.throwIfAborted();

            const turn = takeTurn(signal);

            if (turn) {
                await turn;
            }

            try {
                signal.throwIfAborted();

                return await action();
            } finally {
                endTurn();
            }
        },
    };
}
