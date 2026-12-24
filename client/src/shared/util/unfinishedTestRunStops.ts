const RECORD_KEY_PREFIX = 'bytechef.test-run-stop.';
const RECORD_LIFETIME_MILLIS = 15 * 60 * 1000;

const TEST_RUN_ENDPOINTS = ['aiAgent', 'workflow'] as const;

export type TestRunEndpointType = (typeof TEST_RUN_ENDPOINTS)[number];

interface UnfinishedTestRunStopI {
    endpoint: TestRunEndpointType;
    runId: string;
}

const isTestRunEndpoint = (endpoint: string): endpoint is TestRunEndpointType =>
    (TEST_RUN_ENDPOINTS as readonly string[]).includes(endpoint);

const getRecordKey = (endpoint: TestRunEndpointType, runId: string) => `${RECORD_KEY_PREFIX}${endpoint}:${runId}`;

const getRecordKeys = () => Object.keys(localStorage).filter((key) => key.startsWith(RECORD_KEY_PREFIX));

export const recordTestRunStop = (endpoint: TestRunEndpointType, runId: string) => {
    const recordKey = getRecordKey(endpoint, runId);

    try {
        if (!localStorage.getItem(recordKey)) {
            localStorage.setItem(recordKey, String(Date.now()));
        }
    } catch {
        return;
    }
};

export const forgetTestRunStop = (endpoint: TestRunEndpointType, runId: string) => {
    try {
        localStorage.removeItem(getRecordKey(endpoint, runId));
    } catch {
        return;
    }
};

export const forgetTestRunStops = () => {
    try {
        getRecordKeys().forEach((key) => localStorage.removeItem(key));
    } catch {
        return;
    }
};

export const getUnfinishedTestRunStops = (): UnfinishedTestRunStopI[] => {
    try {
        return getRecordKeys().flatMap((key) => {
            const [endpoint, runId] = key.slice(RECORD_KEY_PREFIX.length).split(':');

            const ageMillis = Date.now() - Number(localStorage.getItem(key));

            if (runId && isTestRunEndpoint(endpoint) && ageMillis <= RECORD_LIFETIME_MILLIS) {
                return [{endpoint, runId}];
            }

            localStorage.removeItem(key);

            return [];
        });
    } catch {
        return [];
    }
};
