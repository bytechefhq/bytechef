import {SSERequestType} from '@/shared/hooks/useSSE';
import {reportFailedTestRunStop} from '@/shared/util/reportFailedTestRunStop';

type TestRunRequestType = NonNullable<SSERequestType>;

export const getStartedRunId = (data: unknown): string | undefined => {
    const {jobId, testId} = (data ?? {}) as {jobId?: number | string; testId?: string};

    const runId = jobId ?? testId;

    return runId === undefined ? undefined : String(runId);
};

export const withStopOnAbandonedStart = (
    request: TestRunRequestType,
    stopRun: (runId: string) => Promise<void>
): TestRunRequestType => ({
    ...request,
    onAbandonedStart: (data) => {
        const runId = getStartedRunId(data);

        if (runId) {
            stopRun(runId).catch(reportFailedTestRunStop);
        }
    },
});
