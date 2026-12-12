import {isIntegrationConnectionOnly, isIntegrationPublished} from '@/ee/pages/embedded/shared/integrationPublication';
import {Integration} from '@/ee/shared/middleware/embedded/configuration';

export type IntegrationStatusFilterType =
    'all' | 'connectionOnly' | 'neverPublished' | 'published' | 'unpublishedChanges';

export type IntegrationPublishStateType = Exclude<IntegrationStatusFilterType, 'all'>;

export const INTEGRATION_STATUS_FILTERS: IntegrationStatusFilterType[] = [
    'all',
    'unpublishedChanges',
    'published',
    'neverPublished',
    'connectionOnly',
];

export const INTEGRATION_STATUS_FILTER_LABELS: Record<IntegrationStatusFilterType, string> = {
    all: 'All',
    connectionOnly: 'Connection only',
    neverPublished: 'Never published',
    published: 'Published',
    unpublishedChanges: 'Unpublished changes',
};

export const EMPTY_INTEGRATION_STATUS_FILTER_MESSAGES: Record<IntegrationStatusFilterType, string> = {
    all: 'No integrations to show.',
    connectionOnly: 'Every integration has workflows.',
    neverPublished: 'Every integration with workflows has been published.',
    published: 'No integration is published without changes.',
    unpublishedChanges: 'No published integration has changes waiting.',
};

export function getIntegrationPublishState(integration: Integration): IntegrationPublishStateType {
    if (isIntegrationConnectionOnly(integration)) {
        return 'connectionOnly';
    }

    if (!isIntegrationPublished(integration)) {
        return 'neverPublished';
    }

    return integration.unpublishedChanges ? 'unpublishedChanges' : 'published';
}

export function matchesIntegrationStatusFilter(
    integration: Integration,
    statusFilter: IntegrationStatusFilterType
): boolean {
    return statusFilter === 'all' || getIntegrationPublishState(integration) === statusFilter;
}

export function countIntegrationsByStatusFilter(
    integrations: Integration[]
): Record<IntegrationStatusFilterType, number> {
    const counts: Record<IntegrationStatusFilterType, number> = {
        all: integrations.length,
        connectionOnly: 0,
        neverPublished: 0,
        published: 0,
        unpublishedChanges: 0,
    };

    integrations.forEach((integration) => {
        counts[getIntegrationPublishState(integration)] += 1;
    });

    return counts;
}
