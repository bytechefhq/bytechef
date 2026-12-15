import {ProjectListItemTabType} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import {useCallback} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';

interface OpenProjectI {
    expandedProjectDeploymentId?: number;
    tab: ProjectListItemTabType;
}

const getInitialOpenProjects = (
    searchParams: URLSearchParams,
    locationState: unknown,
    retainedOpenProjects?: Map<number, OpenProjectI>
) => {
    const openProjects = new Map<number, OpenProjectI>(retainedOpenProjects);

    const projectId = Number(searchParams.get('projectId'));

    if (projectId && searchParams.get('tab') === 'deployments') {
        openProjects.set(projectId, {
            expandedProjectDeploymentId: (locationState as {projectDeploymentId?: number} | null)?.projectDeploymentId,
            tab: 'deployments',
        });
    }

    return openProjects;
};

export const useOpenProjects = () => {
    const [searchParams] = useSearchParams();

    const location = useLocation();

    const [openProjects, setOpenProjects] = useRetainedListState<Map<number, OpenProjectI>>(
        'automationProjects',
        (retainedOpenProjects) => getInitialOpenProjects(searchParams, location.state, retainedOpenProjects)
    );

    const handleTabChange = useCallback(
        (projectId: number, tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => {
            setOpenProjects((previousOpenProjects) => {
                const nextOpenProjects = new Map(previousOpenProjects);

                if (tab) {
                    nextOpenProjects.set(projectId, {expandedProjectDeploymentId, tab});
                } else {
                    nextOpenProjects.delete(projectId);
                }

                return nextOpenProjects;
            });
        },
        [setOpenProjects]
    );

    return {handleTabChange, openProjects, setOpenProjects};
};
