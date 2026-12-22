import {ResponseError} from '@/shared/middleware/platform/workflow/test';
import {
    TestRunEndpointType,
    forgetTestRunStop,
    forgetTestRunStops,
    recordTestRunStop,
} from '@/shared/util/unfinishedTestRunStops';

const RETRY_PAUSES_MILLIS = [1000, 2000, 4000];

const stopRequestMaps: Map<string, Promise<void>>[] = [];

const isRepeatable = (error: unknown) => !(error instanceof ResponseError) || error.response.status >= 500;

export const isUnauthorized = (error: unknown) => error instanceof ResponseError && error.response.status === 401;

const sendWithRetries = async (sendStop: () => Promise<void>) => {
    for (const pauseMillis of RETRY_PAUSES_MILLIS) {
        try {
            return await sendStop();
        } catch (error) {
            if (!isRepeatable(error)) {
                throw error;
            }
        }

        await new Promise((resolve) => setTimeout(resolve, pauseMillis));
    }

    return sendStop();
};

export const clearTestRunStops = () => {
    stopRequestMaps.forEach((stopRequests) => stopRequests.clear());

    forgetTestRunStops();
};

export const createTestRunStop = (endpoint: TestRunEndpointType, sendStop: (runId: string) => Promise<void>) => {
    const stopRequests = new Map<string, Promise<void>>();

    stopRequestMaps.push(stopRequests);

    return (runId: string): Promise<void> => {
        const sentStopRequest = stopRequests.get(runId);

        if (sentStopRequest) {
            return sentStopRequest;
        }

        recordTestRunStop(endpoint, runId);

        const stopRequest = sendWithRetries(() => sendStop(runId));

        stopRequests.set(runId, stopRequest);

        stopRequest.then(
            () => forgetTestRunStop(endpoint, runId),
            (error) => {
                stopRequests.delete(runId);

                if (!isUnauthorized(error)) {
                    forgetTestRunStop(endpoint, runId);
                }
            }
        );

        return stopRequest;
    };
};
