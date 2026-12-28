export interface TimeLimitI {
    createError: () => Error;
    signal: AbortSignal;
    time: number;
}

export function runWithTimeLimit<ValueType>(
    action: (signal: AbortSignal) => Promise<ValueType>,
    {createError, signal, time}: TimeLimitI
): Promise<ValueType> {
    return new Promise((resolve, reject) => {
        const abortController = new AbortController();

        const cancel = () => abortController.abort(signal.reason);

        const end = () => {
            clearTimeout(timeoutId);

            signal.removeEventListener('abort', cancel);
        };

        const timeoutId = setTimeout(() => {
            end();

            reject(createError());

            abortController.abort();
        }, time);

        signal.addEventListener('abort', cancel, {once: true});

        action(abortController.signal).then(
            (value) => {
                end();

                resolve(value);
            },
            (error) => {
                end();

                reject(error);
            }
        );
    });
}
