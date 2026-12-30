export default function getAgentMutationScope(agentId: string) {
    return {id: `aiAgent-${agentId}`};
}
