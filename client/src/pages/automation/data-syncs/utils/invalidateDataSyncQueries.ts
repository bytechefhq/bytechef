import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {type QueryClient} from '@tanstack/react-query';

interface InvalidateDataSyncQueriesOptionsI {
    projects?: boolean;
}

export default function invalidateDataSyncQueries(
    queryClient: QueryClient,
    options: InvalidateDataSyncQueriesOptionsI = {}
) {
    void queryClient.invalidateQueries({queryKey: ['dataSync']});
    void queryClient.invalidateQueries({queryKey: ['dataSyncs']});
    void queryClient.invalidateQueries({queryKey: ['dataSyncDeployments']});

    if (options.projects) {
        void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
    }
}
