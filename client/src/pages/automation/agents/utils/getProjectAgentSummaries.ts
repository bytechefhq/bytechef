import getAgentPath from '@/pages/automation/agents/utils/getAgentPath';

interface ProjectAgentI {
    id: string;
    projectId: string;
}

export interface ProjectAgentSummaryI {
    count: number;
    firstAgentPath: string;
}

const getProjectAgentSummaries = (agents: ProjectAgentI[]): Map<number, ProjectAgentSummaryI> => {
    const summaries = new Map<number, ProjectAgentSummaryI>();

    for (const agent of agents) {
        const agentProjectId = +agent.projectId;
        const summary = summaries.get(agentProjectId);

        if (summary) {
            summary.count += 1;
        } else {
            summaries.set(agentProjectId, {count: 1, firstAgentPath: getAgentPath(agent)});
        }
    }

    return summaries;
};

export default getProjectAgentSummaries;
