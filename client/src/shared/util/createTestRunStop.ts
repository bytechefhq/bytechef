import {ResponseError} from '@/shared/middleware/platform/workflow/test';

const RETRY_PAUSES_MILLIS = [1000, 2000, 4000];

const stopRequestMaps: Map<string, Promise<void>>[] = [];

const isRepeatable = (error: unknown) => !(error instanceof ResponseError) || error.response.status >= 500;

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

export const clearTestRunStops = () => stopRequestMaps.forEach((stopRequests) => stopRequests.clear());

export const createTestRunStop = (sendStop: (runId: string) => Promise<void>) => {
    const stopRequests = new Map<string, Promise<void>>();

    stopRequestMaps.push(stopRequests);

    return (runId: string): Promise<void> => {
        const sentStopRequest = stopRequests.get(runId);

        if (sentStopRequest) {
            return sentStopRequest;
        }

        const stopRequest = sendWithRetries(() => sendStop(runId));

        stopRequests.set(runId, stopRequest);

        stopRequest.catch(() => stopRequests.delete(runId));

        return stopRequest;
    };
};
