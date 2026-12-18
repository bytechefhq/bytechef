import {ProjectKeys, useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useRef} from 'react';

interface UseProjectOfItemProps {
    itemUpdatedAt: number;
    projectId?: string;
}

const useProjectOfItem = ({itemUpdatedAt, projectId}: UseProjectOfItemProps) => {
    const previousItemUpdatedAtRef = useRef(itemUpdatedAt);

    const queryClient = useQueryClient();

    const {data: project} = useGetProjectQuery(Number(projectId ?? 0), undefined, !!projectId);

    useEffect(() => {
        const previousItemUpdatedAt = previousItemUpdatedAtRef.current;

        previousItemUpdatedAtRef.current = itemUpdatedAt;

        if (!projectId || !previousItemUpdatedAt || previousItemUpdatedAt === itemUpdatedAt) {
            return;
        }

        void queryClient.invalidateQueries({exact: true, queryKey: ProjectKeys.project(Number(projectId))});
    }, [itemUpdatedAt, projectId, queryClient]);

    return project;
};

export default useProjectOfItem;
