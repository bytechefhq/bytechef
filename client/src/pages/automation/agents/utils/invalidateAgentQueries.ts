import {type QueryClient} from '@tanstack/react-query';

export default function invalidateAgentQueries(queryClient: QueryClient) {
    void queryClient.invalidateQueries({queryKey: ['aiAgent']});
    void queryClient.invalidateQueries({queryKey: ['aiAgents']});
}
