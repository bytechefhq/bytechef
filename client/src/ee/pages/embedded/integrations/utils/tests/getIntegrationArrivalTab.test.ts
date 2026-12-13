import {Integration} from '@/ee/shared/middleware/embedded/configuration';
import {describe, expect, it} from 'vitest';

import {getIntegrationArrivalTab} from '../getIntegrationArrivalTab';

const createIntegration = (integration: Partial<Integration>) =>
    ({componentName: 'test', developmentConfigurationCount: 0, ...integration}) as Integration;

describe('getIntegrationArrivalTab', () => {
    it('opens the actions tab of a connection-only integration', () => {
        expect(getIntegrationArrivalTab(createIntegration({}))).toBe('actions');
    });

    it('opens the workflows tab of an integration with workflows', () => {
        expect(getIntegrationArrivalTab(createIntegration({integrationWorkflowIds: [1]}))).toBe('workflows');
    });

    it('keeps a code integration with nothing to show collapsed', () => {
        expect(getIntegrationArrivalTab(createIntegration({codeWorkflow: true}))).toBeUndefined();
    });

    it('opens the workflows tab of a code integration that has configurations', () => {
        expect(
            getIntegrationArrivalTab(createIntegration({codeWorkflow: true, developmentConfigurationCount: 2}))
        ).toBe('workflows');
    });
});
