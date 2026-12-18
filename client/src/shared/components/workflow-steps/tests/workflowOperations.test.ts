import {describe, expect, it} from 'vitest';

import {collectOperationTypes, getOperation, humanizeOperationName} from '../utils/workflowOperations';

const componentTitles = new Map([['googleMail', 'Gmail']]);

describe('humanizeOperationName', () => {
    it('turns operation names into readable text and keeps acronyms', () => {
        expect(humanizeOperationName('sendChannelMessage')).toBe('Send channel message');
        expect(humanizeOperationName('autoRespondWithHTTP200')).toBe('Auto respond with HTTP200');
    });
});

describe('collectOperationTypes', () => {
    it('finds the operations nested in flow controls and ignores values that only look like one', () => {
        const operationTypes = new Set<string>();

        collectOperationTypes(
            [
                {
                    name: 'condition_1',
                    parameters: {caseTrue: [{name: 'slack_1', type: 'slack/v1/sendChannelMessage'}]},
                    type: 'condition/v1',
                },
                {name: 'googleMail_1', parameters: {type: 'text/v1/plain'}, type: 'googleMail/v1/sendEmail'},
            ],
            operationTypes
        );

        expect([...operationTypes]).toEqual(['condition/v1', 'slack/v1/sendChannelMessage', 'googleMail/v1/sendEmail']);
    });

    it('finds the elements of an agent by the name the server gives them', () => {
        const operationTypes = new Set<string>();

        collectOperationTypes({model: {type: 'openAi/v1/model', workflowNodeName: 'openAi_1'}}, operationTypes);

        expect([...operationTypes]).toEqual(['openAi/v1/model']);
    });
});

describe('getOperation', () => {
    it('labels an operation with its app, by title when that is known', () => {
        expect(getOperation('googleMail/v1/sendEmail', componentTitles).label).toBe('Gmail · Send email');
        expect(getOperation('openAi/v1/model', componentTitles).label).toBe('Open ai · Model');
        expect(getOperation('condition/v1', componentTitles).label).toBe('Condition');
    });
});
