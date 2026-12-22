import invalidateAppDeploymentQueries from '@/pages/automation/apps/utils/invalidateAppDeploymentQueries';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';

export default function useInvalidateAppDeploymentQueries() {
    const queryClient = useQueryClient();

    return useCallback(() => invalidateAppDeploymentQueries(queryClient), [queryClient]);
}
