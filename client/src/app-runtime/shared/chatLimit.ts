const MAXIMUM_REQUESTS = 10;
const WINDOW_LENGTH = 10_000;

export function limitChatRequests<T>(send: (request: T) => void) {
    let latestRequest: {request: T} | undefined;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;
    let times: number[] = [];

    const sendLatest = () => {
        timeoutId = undefined;

        if (latestRequest) {
            const {request} = latestRequest;

            latestRequest = undefined;

            receive(request);
        }
    };

    const receive = (request: T) => {
        if (timeoutId !== undefined) {
            latestRequest = {request};

            return;
        }

        const now = performance.now();

        times = times.filter((time) => now - time < WINDOW_LENGTH);

        if (times.length < MAXIMUM_REQUESTS) {
            times.push(now);

            send(request);
        } else {
            latestRequest = {request};
            timeoutId = setTimeout(sendLatest, Math.ceil(times[0] + WINDOW_LENGTH - now));
        }
    };

    return receive;
}
