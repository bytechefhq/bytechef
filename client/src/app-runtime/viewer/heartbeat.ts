export interface HeartbeatOptionsI {
    getTime?: () => number;
    isHidden?: () => boolean;
    onSilence: () => void;
    sendPing: (sequence: number) => void;
}

export interface HeartbeatI {
    receive: (sequence: unknown) => void;
    start: () => void;
    stop: () => void;
}

const MAXIMUM_SILENCE = 5000;
const PING_INTERVAL = 1000;
const SLEEP_TIME = 60_000;

export function createHeartbeat({
    getTime = () => performance.now(),
    isHidden = () => document.hidden,
    onSilence,
    sendPing,
}: HeartbeatOptionsI): HeartbeatI {
    let intervalId: ReturnType<typeof setInterval> | undefined;
    let lastBeatTime = 0;
    let openPing: {sentAt: number; sequence: number} | undefined;
    let sequence = 0;

    const stop = () => clearInterval(intervalId);

    const beat = () => {
        const now = getTime();
        const pause = now - lastBeatTime;

        lastBeatTime = now;

        if (isHidden() || pause > SLEEP_TIME) {
            openPing = undefined;

            return;
        }

        if (pause - PING_INTERVAL > MAXIMUM_SILENCE || (openPing && now - openPing.sentAt > MAXIMUM_SILENCE)) {
            stop();

            onSilence();

            return;
        }

        if (!openPing) {
            openPing = {sentAt: now, sequence: ++sequence};

            sendPing(sequence);
        }
    };

    return {
        receive: (receivedSequence) => {
            if (openPing?.sequence === receivedSequence) {
                openPing = undefined;
            }
        },
        start: () => {
            lastBeatTime = getTime();

            intervalId = setInterval(beat, PING_INTERVAL);
        },
        stop,
    };
}
