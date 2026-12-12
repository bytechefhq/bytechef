import {ProjectApi, ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {ProjectVersionKeys} from '@/shared/queries/automation/projectVersions.queries';
import {useQueries} from '@tanstack/react-query';
import {useMemo} from 'react';

import {getLatestPublishedVersion} from '../utils/deploymentStatus';

export const useLatestPublishedVersions = (projectDeployments?: ProjectDeployment[]): Map<number, number> => {
    const projectIds = useMemo(
        () =>
            [...new Set((projectDeployments ?? []).map((projectDeployment) => projectDeployment.projectId))].filter(
                (projectId): projectId is number => projectId !== undefined
            ),
        [projectDeployments]
    );

    return useQueries({
        combine: (results) =>
            new Map(
                projectIds
                    .map((projectId, index): [number, number | undefined] => [
                        projectId,
                        getLatestPublishedVersion(results[index]?.data),
                    ])
                    .filter((entry): entry is [number, number] => entry[1] !== undefined)
            ),
        queries: projectIds.map((projectId) => ({
            queryFn: () => new ProjectApi().getProjectVersions({id: projectId}),
            queryKey: ProjectVersionKeys.projectProjectVersions(projectId),
        })),
    });
};
