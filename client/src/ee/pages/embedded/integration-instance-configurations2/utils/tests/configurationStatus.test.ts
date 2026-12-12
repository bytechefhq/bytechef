import {IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {describe, expect, it} from 'vitest';

import {
    countConfigurationsByStatusFilter,
    getConfigurationLastExecutionDate,
    groupConfigurationsByIntegration,
    matchesConfigurationSearch,
    sortConfigurations,
} from '../configurationStatus';

const slackProduction = {
    enabled: true,
    id: 1,
    integration: {id: 10, name: 'Slack'},
    integrationId: 10,
    integrationInstanceConfigurationWorkflows: [
        {lastExecutionDate: new Date('2026-11-20T10:00:00Z')},
        {lastExecutionDate: new Date('2026-11-25T10:00:00Z')},
    ],
    integrationVersion: 2,
    name: 'Production',
} as IntegrationInstanceConfiguration;

const slackStaging = {
    enabled: false,
    id: 2,
    integration: {id: 10, name: 'Slack'},
    integrationId: 10,
    integrationInstanceConfigurationWorkflows:
        [] as IntegrationInstanceConfiguration['integrationInstanceConfigurationWorkflows'],
    integrationVersion: 3,
    name: 'Staging',
} as IntegrationInstanceConfiguration;

const hubspotDefault = {
    enabled: true,
    id: 3,
    integration: {id: 20, name: 'HubSpot'},
    integrationId: 20,
    integrationInstanceConfigurationWorkflows: [{lastExecutionDate: new Date('2026-11-01T10:00:00Z')}],
    integrationVersion: 1,
    name: 'Default',
} as IntegrationInstanceConfiguration;

const configurations = [slackProduction, slackStaging, hubspotDefault];

const latestPublishedVersions = new Map([
    [10, 3],
    [20, 1],
]);

describe('getConfigurationLastExecutionDate', () => {
    it('takes the latest run of any of its workflows', () => {
        expect(getConfigurationLastExecutionDate(slackProduction)).toEqual(new Date('2026-11-25T10:00:00Z'));
    });

    it('has no date when no workflow has run', () => {
        expect(getConfigurationLastExecutionDate(slackStaging)).toBeUndefined();
    });
});

describe('countConfigurationsByStatusFilter', () => {
    it('counts each status, an update being a published version above the configured one', () => {
        expect(countConfigurationsByStatusFilter(configurations, latestPublishedVersions)).toEqual({
            all: 3,
            disabled: 1,
            enabled: 2,
            updateAvailable: 1,
        });
    });
});

describe('matchesConfigurationSearch', () => {
    it('matches the configuration name or its integration name', () => {
        expect(matchesConfigurationSearch(slackStaging, 'stag')).toBe(true);
        expect(matchesConfigurationSearch(slackStaging, 'slack')).toBe(true);
        expect(matchesConfigurationSearch(hubspotDefault, 'slack')).toBe(false);
    });
});

describe('sortConfigurations', () => {
    it('sorts by last run with configurations that never ran last', () => {
        expect(
            sortConfigurations(configurations, {direction: 'desc', key: 'lastRun'}).map(
                (configuration) => configuration.id
            )
        ).toEqual([1, 3, 2]);
    });

    it('sorts by version', () => {
        expect(
            sortConfigurations(configurations, {direction: 'desc', key: 'version'}).map(
                (configuration) => configuration.id
            )
        ).toEqual([2, 1, 3]);
    });
});

describe('groupConfigurationsByIntegration', () => {
    it('groups by integration in name order, keeping the order within each group', () => {
        expect(
            groupConfigurationsByIntegration(configurations).map((group) => [
                group.integrationName,
                group.configurations.map((configuration) => configuration.id),
            ])
        ).toEqual([
            ['HubSpot', [3]],
            ['Slack', [1, 2]],
        ]);
    });
});
