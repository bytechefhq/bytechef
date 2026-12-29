import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {describe, expect, it} from 'vitest';

import getLatestComponentDefinition from '../getLatestComponentDefinition';

const slackVersion1 = {name: 'slack', version: 1} as ComponentDefinitionBasic;
const slackVersion2 = {name: 'slack', version: 2} as ComponentDefinitionBasic;
const gmailVersion3 = {name: 'gmail', version: 3} as ComponentDefinitionBasic;

describe('getLatestComponentDefinition', () => {
    it('picks the highest version whatever the order of the list', () => {
        expect(getLatestComponentDefinition([slackVersion1, slackVersion2], 'slack')).toBe(slackVersion2);
        expect(getLatestComponentDefinition([slackVersion2, slackVersion1], 'slack')).toBe(slackVersion2);
    });

    it('ignores the versions of other components', () => {
        expect(getLatestComponentDefinition([gmailVersion3, slackVersion1], 'slack')).toBe(slackVersion1);
    });

    it('returns undefined when no definition has the name', () => {
        expect(getLatestComponentDefinition([gmailVersion3], 'slack')).toBeUndefined();
        expect(getLatestComponentDefinition([], 'slack')).toBeUndefined();
    });
});
