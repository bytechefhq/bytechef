import {ResponseError} from '@/shared/middleware/platform/workflow/test';
import {toast} from 'sonner';

export const reportFailedTestRunStop = (error: unknown) => {
    console.error('Failed to stop the test run:', error);

    if (!(error instanceof ResponseError)) {
        toast.error('Failed to stop the test run. It may still be running.');
    }
};
