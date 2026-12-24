import {isUnauthorized} from '@/shared/util/createTestRunStop';
import {reportFailedTestRunStop} from '@/shared/util/reportFailedTestRunStop';
import {stopAiAgentTestRun} from '@/shared/util/stopAiAgentTestRun';
import {stopWorkflowTestRun} from '@/shared/util/stopWorkflowTestRun';
import {getUnfinishedTestRunStops} from '@/shared/util/unfinishedTestRunStops';

const STOP_TEST_RUN = {aiAgent: stopAiAgentTestRun, workflow: stopWorkflowTestRun};

export const resendTestRunStops = () =>
    getUnfinishedTestRunStops().forEach(({endpoint, runId}) => {
        STOP_TEST_RUN[endpoint](runId).catch((error) => {
            if (!isUnauthorized(error)) {
                reportFailedTestRunStop(error);
            }
        });
    });
