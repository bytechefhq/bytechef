import {Integration} from '@/ee/shared/middleware/embedded/configuration';
import {describe, expect, it} from 'vitest';

import {
    countIntegrationsByStatusFilter,
    getIntegrationPublishState,
    matchesIntegrationStatusFilter,
} from '../integrationStatus';

const integration = (overrides: Partial<Integration>): Integration =>
    ({componentName: 'slack', integrationWorkflowIds: [1], name: 'Slack', ...overrides}) as Integration;

describe('getIntegrationPublishState', () => {
    it('calls an integration with workflows that was never published never published', () => {
        expect(getIntegrationPublishState(integration({}))).toBe('neverPublished');
    });

    it('calls a published integration without changes published', () => {
        expect(
            getIntegrationPublishState(
                integration({lastIntegrationVersion: 3, lastPublishedDate: new Date(), unpublishedChanges: false})
            )
        ).toBe('published');
    });

    it('calls a published integration with changes waiting unpublished changes', () => {
        expect(
            getIntegrationPublishState(
                integration({lastIntegrationVersion: 3, lastPublishedDate: new Date(), unpublishedChanges: true})
            )
        ).toBe('unpublishedChanges');
    });

    it('calls an integration without workflows connection only, since it needs no publishing', () => {
        expect(getIntegrationPublishState(integration({integrationWorkflowIds: []}))).toBe('connectionOnly');
    });

    it('keeps a code integration without workflows in the publish states', () => {
        expect(getIntegrationPublishState(integration({codeWorkflow: true, integrationWorkflowIds: []}))).toBe(
            'neverPublished'
        );
    });
});

describe('integration status filters', () => {
    const integrations = [
        integration({id: 1}),
        integration({id: 2, lastIntegrationVersion: 2, lastPublishedDate: new Date()}),
        integration({id: 3, integrationWorkflowIds: []}),
    ];

    it('counts each integration in exactly one status besides All', () => {
        expect(countIntegrationsByStatusFilter(integrations)).toEqual({
            all: 3,
            connectionOnly: 1,
            neverPublished: 1,
            published: 1,
            unpublishedChanges: 0,
        });
    });

    it('matches All and the integration own status only', () => {
        expect(matchesIntegrationStatusFilter(integrations[2], 'all')).toBe(true);
        expect(matchesIntegrationStatusFilter(integrations[2], 'connectionOnly')).toBe(true);
        expect(matchesIntegrationStatusFilter(integrations[2], 'neverPublished')).toBe(false);
    });
});
