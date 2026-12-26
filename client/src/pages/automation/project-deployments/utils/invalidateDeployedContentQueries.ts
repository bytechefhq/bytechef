import invalidateAppDeploymentQueries from '@/pages/automation/apps/utils/invalidateAppDeploymentQueries';
import {type QueryClient} from '@tanstack/react-query';

export default function invalidateDeployedContentQueries(queryClient: QueryClient) {
    void queryClient.invalidateQueries({queryKey: ['aiAgentDeployments']});
    void queryClient.invalidateQueries({queryKey: ['dataSyncDeployments']});

    invalidateAppDeploymentQueries(queryClient);
}
