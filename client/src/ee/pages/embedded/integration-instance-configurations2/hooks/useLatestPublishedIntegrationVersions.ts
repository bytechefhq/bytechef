import {
    IntegrationApi,
    IntegrationInstanceConfiguration,
    IntegrationStatus,
    IntegrationVersion,
} from '@/ee/shared/middleware/embedded/configuration';
import {IntegrationVersionKeys} from '@/ee/shared/queries/embedded/integrationVersions.queries';
import {useQueries} from '@tanstack/react-query';
import {useMemo} from 'react';

const getLatestPublishedVersion = (integrationVersions?: IntegrationVersion[]) => {
    const publishedVersions = (integrationVersions ?? [])
        .filter((integrationVersion) => integrationVersion.status === IntegrationStatus.Published)
        .map((integrationVersion) => integrationVersion.version ?? 0);

    return publishedVersions.length > 0 ? Math.max(...publishedVersions) : undefined;
};

export const useLatestPublishedIntegrationVersions = (
    configurations?: IntegrationInstanceConfiguration[]
): Map<number, number> => {
    const integrationIds = useMemo(
        () =>
            [...new Set((configurations ?? []).map((configuration) => configuration.integrationId))].filter(
                (integrationId): integrationId is number => integrationId !== undefined
            ),
        [configurations]
    );

    return useQueries({
        combine: (results) =>
            new Map(
                integrationIds
                    .map((integrationId, index): [number, number | undefined] => [
                        integrationId,
                        getLatestPublishedVersion(results[index]?.data),
                    ])
                    .filter((entry): entry is [number, number] => entry[1] !== undefined)
            ),
        queries: integrationIds.map((integrationId) => ({
            queryFn: () => new IntegrationApi().getIntegrationVersions({id: integrationId}),
            queryKey: IntegrationVersionKeys.integrationIntegrationVersions(integrationId),
        })),
    });
};
