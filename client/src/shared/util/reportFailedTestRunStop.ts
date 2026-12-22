import {ResponseError} from '@/shared/middleware/platform/workflow/test';
import {toast} from 'sonner';

const reportedErrors = new WeakSet<object>();

export const reportFailedTestRunStop = (error: unknown) => {
    if (error instanceof Error) {
        if (reportedErrors.has(error)) {
            return;
        }

        reportedErrors.add(error);
    }

    console.error('Failed to stop the test run:', error);

    if (!(error instanceof ResponseError)) {
        toast.error('Failed to stop the test run. It may still be running.');
    }
};
