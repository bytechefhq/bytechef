import {createSampleBackend} from '@/app-runtime/sample/createSampleBackend';
import {isNotAvailableError} from '@/app-runtime/sample/sampleErrors';

import type {SampleTableI, SampleUserI, SampleWorkflowI} from '@/app-runtime/sample/sampleTypes';

import type {SampleDataI} from './viewBackend';

export const sampleData: SampleDataI = {
    createSendCall: ({tables, user, workflows}, appId) => {
        const sampleBackend = createSampleBackend({
            appId,
            tables: tables as SampleTableI[],
            user: user as SampleUserI,
            workflows: workflows as SampleWorkflowI[],
        });

        return sampleBackend.sendCall;
    },
    isUnavailableError: isNotAvailableError,
};
