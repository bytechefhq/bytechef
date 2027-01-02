import {describe, expect, it} from 'vitest';

import {CallError} from '../../shared/chat/callErrors';
import {createSampleBackend} from '../createSampleBackend';
import tableCallCases from './tableCallCases.json';

import type {CallRequestI} from '../../worker/protocol';
import type {SampleRowI, SampleTableI, SampleUserI} from '../sampleTypes';

interface StepI {
    answer?: unknown;
    call: CallRequestI;
    refusal?: {code: string; message: string};
}

interface TableCallCasesI {
    cases: {name: string; steps: StepI[]}[];
    rows: Record<string, SampleRowI[]>;
    tables: SampleTableI[];
    user: SampleUserI;
}

const {cases, rows, tables, user} = tableCallCases as unknown as TableCallCasesI;

describe('the cases shared with the server', () => {
    it.each(cases)('$name', async ({steps}) => {
        const {sendCall} = createSampleBackend({appId: 7, rows, tables, user, workflows: []});

        for (const {answer, call, refusal} of steps) {
            const settledCall = await sendCall(call).then(
                (value) => ({answer: value}),
                (error: unknown) => {
                    if (!(error instanceof CallError)) {
                        throw error;
                    }

                    return {refusal: {code: error.code, message: error.message}};
                }
            );

            expect(settledCall).toEqual(refusal ? {refusal} : {answer});
        }
    });
});
