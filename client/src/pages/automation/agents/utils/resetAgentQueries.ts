import {type QueryClient} from '@tanstack/react-query';

export default function resetAgentQueries(queryClient: QueryClient) {
    void queryClient.resetQueries({queryKey: ['aiAgent']});
    void queryClient.invalidateQueries({queryKey: ['aiAgents']});
}
