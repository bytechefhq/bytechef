import {CallError} from '@/app-runtime/shared/chat/callErrors';
import {describe, expect, it, vi} from 'vitest';

import {type HostType, createAppTools} from '../appTools';

const SHA256 = 'a'.repeat(64);

const createTools = (result: {content: {text: string; type: 'text'}[]; isError?: boolean}) => {
    const callServerTool = vi.fn(async () => result);

    return {callServerTool, tools: createAppTools({callServerTool} as unknown as HostType, 7)};
};

const toResult = (value: unknown) => ({content: [{text: JSON.stringify(value), type: 'text' as const}]});

describe('createAppTools', () => {
    it('reads the app and the state of its source', async () => {
        const {callServerTool, tools} = createTools(toResult({sourceSha256: SHA256}));

        expect(await tools.readApp()).toEqual({sourceSha256: SHA256});
        expect(await tools.getSourceSha256()).toBe(SHA256);

        expect(callServerTool.mock.calls).toEqual([
            [{arguments: {appId: 7}, name: 'readAppView'}],
            [{arguments: {appId: 7}, name: 'getAppViewState'}],
        ]);
    });

    it('knows an app without a source', async () => {
        const {tools} = createTools(toResult({sourceSha256: null}));

        expect(await tools.getSourceSha256()).toBeNull();
    });

    it('sends a report and a selection in the shape of the server', async () => {
        const {callServerTool, tools} = createTools(toResult({}));

        await tools.report({errors: [{line: 3, place: 'RENDER'}], sha256: SHA256, state: 'FAILED'});
        await tools.select(SHA256, {column: 'title', line: 3, names: ['Button'], parents: []});

        expect(callServerTool.mock.calls).toEqual([
            [
                {
                    arguments: {
                        appId: 7,
                        report: {errors: [{line: 3, place: 'RENDER'}], sourceSha256: SHA256, state: 'FAILED'},
                    },
                    name: 'reportAppView',
                },
            ],
            [
                {
                    arguments: {
                        appId: 7,
                        selection: {column: 'title', line: 3, names: ['Button'], parents: [], sourceSha256: SHA256},
                    },
                    name: 'selectInAppView',
                },
            ],
        ]);
    });

    it('passes on the sentence of a refusal', async () => {
        const {tools} = createTools({content: [{text: 'You may not manage this app.', type: 'text'}], isError: true});

        await expect(tools.readApp()).rejects.toEqual(new CallError('You may not manage this app.'));
    });

    it.each(['', 'no json', '[1]', '"text"'])('refuses the answer %j', async (text) => {
        const {tools} = createTools({content: [{text, type: 'text'}]});

        await expect(tools.readApp()).rejects.toThrow('ByteChef sent an answer that cannot be read.');
    });
});
