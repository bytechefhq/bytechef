export interface StartWindowI {
    getWaitTime: () => number;
    take: () => void;
}

const WINDOW_TIME = 1000;

export function createStartWindow(perSecond: number): StartWindowI {
    let startTimes: number[] = [];

    return {
        getWaitTime: () => {
            const now = performance.now();

            startTimes = startTimes.filter((startTime) => now - startTime < WINDOW_TIME);

            return startTimes.length >= perSecond ? startTimes[0] + WINDOW_TIME - now : 0;
        },
        take: () => {
            startTimes.push(performance.now());
        },
    };
}
