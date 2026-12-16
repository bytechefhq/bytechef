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

const MAXIMUM_BEAT_DELAY = 1000;
const MAXIMUM_SILENCE = 5000;
const PING_INTERVAL = 1000;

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

    const stop = () => {
        clearInterval(intervalId);

        document.removeEventListener('visibilitychange', restart);
    };

    const ping = (now: number) => {
        openPing = {sentAt: now, sequence: ++sequence};

        sendPing(sequence);
    };

    const beat = () => {
        const now = getTime();

        const isLate = now - lastBeatTime > PING_INTERVAL + MAXIMUM_BEAT_DELAY;

        lastBeatTime = now;

        if (isHidden()) {
            openPing = undefined;
        } else if (!openPing || isLate) {
            ping(now);
        } else if (now - openPing.sentAt > MAXIMUM_SILENCE) {
            stop();

            onSilence();
        }
    };

    const restart = () => {
        openPing = undefined;

        beat();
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

            document.addEventListener('visibilitychange', restart);
        },
        stop,
    };
}
