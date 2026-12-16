import {isRecord} from './frameCalls';
import {toHex} from './sha256';

type RunStateType = 'running' | 'unresponsive';

export interface RunI {
    finish: (end: 'clean' | 'unresponsive') => void;
}

export interface EndMemoryI {
    accept: () => void;
    hasUncleanEnd: () => Promise<boolean>;
    startRun: () => RunI;
}

const CHECK_INTERVAL = 250;
const CHECK_TIME = 3000;
const KEEP_TIME = 7 * 24 * 60 * 60 * 1000;
const LEAVE_TIME = 1000;
const MAXIMUM_PAUSE = 3000;
const PREFIX = 'bytechef.appViewer.';
const REFRESH_INTERVAL = 1000;

export function createEndMemory(instanceId: string, userId: number | string): EndMemoryI {
    const appPrefix = `${PREFIX}${JSON.stringify([instanceId, String(userId)])}.`;

    let uncleanNames: string[] = [];

    return {
        accept: () => uncleanNames.splice(0).forEach(removeEntry),
        hasUncleanEnd: async () => {
            dropOldEntries();

            const entries = new Map(
                listNames(appPrefix).map((name): [string, string | undefined] => [name, readEntry(name)])
            );

            uncleanNames = [...entries.keys()].filter((name) => getState(entries.get(name)) === 'unresponsive');

            if (uncleanNames.length > 0) {
                return true;
            }

            let unchangedNames = [...entries.keys()];

            for (let passedTime = 0; passedTime < CHECK_TIME && unchangedNames.length > 0;) {
                await new Promise((resolve) => setTimeout(resolve, CHECK_INTERVAL));

                passedTime += CHECK_INTERVAL;

                unchangedNames = unchangedNames.filter((name) => {
                    const value = readEntry(name);

                    return value === entries.get(name) || getState(value) === 'unresponsive';
                });
            }

            uncleanNames = unchangedNames;

            return uncleanNames.length > 0;
        },
        startRun: () => startRun(`${appPrefix}${toHex(crypto.getRandomValues(new Uint8Array(16)))}`),
    };
}

function startRun(name: string): RunI {
    let isFinished = false;
    let isLeft = false;
    let isShown = !document.hidden;
    let lastRefreshTime = performance.now();
    let pauseEndTime = -Infinity;

    const refresh = () => {
        const now = performance.now();

        const isPauseEnd = isShown && now - lastRefreshTime > MAXIMUM_PAUSE;

        if (isPauseEnd && readEntry(name)) {
            pauseEndTime = now;
        }

        isShown = !isLeft && !document.hidden;
        lastRefreshTime = now;

        if (isShown) {
            if (!isPauseEnd) {
                writeEntry(name, 'running');
            }
        } else if (now - pauseEndTime < LEAVE_TIME) {
            writeEntry(name, 'unresponsive');
        } else {
            removeEntry(name);
        }
    };

    const handlePageHide = () => {
        isLeft = true;

        refresh();
    };

    const handlePageShow = () => {
        isLeft = false;

        refresh();
    };

    const intervalId = window.setInterval(refresh, REFRESH_INTERVAL);

    document.addEventListener('visibilitychange', refresh);
    window.addEventListener('pagehide', handlePageHide);
    window.addEventListener('pageshow', handlePageShow);

    refresh();

    return {
        finish: (end) => {
            if (isFinished) {
                return;
            }

            isFinished = true;

            window.clearInterval(intervalId);

            document.removeEventListener('visibilitychange', refresh);
            window.removeEventListener('pagehide', handlePageHide);
            window.removeEventListener('pageshow', handlePageShow);

            if (end === 'unresponsive') {
                writeEntry(name, 'unresponsive');
            } else {
                removeEntry(name);
            }
        },
    };
}

function dropOldEntries() {
    listNames(PREFIX)
        .filter((name) => {
            const entry = parseEntry(readEntry(name));

            return !entry || Math.abs(Date.now() - entry.time) > KEEP_TIME;
        })
        .forEach(removeEntry);
}

function getState(value: string | undefined) {
    return parseEntry(value)?.state;
}

function listNames(prefix: string) {
    return (withStorage((storage) => Object.keys(storage)) ?? []).filter((name) => name.startsWith(prefix));
}

function parseEntry(value: string | undefined): {state: RunStateType; time: number} | undefined {
    try {
        const entry: unknown = JSON.parse(value ?? '');

        if (
            isRecord(entry) &&
            (entry.state === 'running' || entry.state === 'unresponsive') &&
            typeof entry.time === 'number'
        ) {
            return {state: entry.state, time: entry.time};
        }
    } catch {
        return undefined;
    }
}

function readEntry(name: string) {
    return withStorage((storage) => storage.getItem(name)) ?? undefined;
}

function removeEntry(name: string) {
    withStorage((storage) => storage.removeItem(name));
}

function withStorage<T>(access: (storage: Storage) => T) {
    try {
        return access(window.localStorage);
    } catch {
        return undefined;
    }
}

function writeEntry(name: string, state: RunStateType) {
    withStorage((storage) => storage.setItem(name, JSON.stringify({state, time: Date.now()})));
}
