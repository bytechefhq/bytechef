import {type QueryClient} from '@tanstack/react-query';

export default function resetDataSyncQueries(queryClient: QueryClient) {
    void queryClient.resetQueries({queryKey: ['dataSync']});
    void queryClient.invalidateQueries({queryKey: ['dataSyncs']});
}
