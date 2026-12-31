import useAgents from '@/pages/automation/agents/hooks/useAgents';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import useAgentDeployments from '@/pages/automation/project-deployments/hooks/useAgentDeployments';
import useDataSyncDeployments from '@/pages/automation/project-deployments/hooks/useDataSyncDeployments';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {useMemo} from 'react';

const useProjectDeploymentContents = (projectDeployment: ProjectDeployment) => {
    const {agents} = useAgents();
    const {agentDeployments: allAgentDeployments} = useAgentDeployments();
    const {dataSyncs} = useDataSyncs();
    const {dataSyncDeployments: allDataSyncDeployments} = useDataSyncDeployments();

    return useMemo(() => {
        const agentDeployments = allAgentDeployments.filter(
            (agentDeployment) => +agentDeployment.id === projectDeployment.id
        );

        const agentWorkflowIds = new Set(
            agentDeployments.flatMap((agentDeployment) =>
                agentDeployment.workflows.map((workflow) => workflow.workflowId)
            )
        );
        const agentWorkflowUuids = new Set(agents.map((agent) => agent.projectWorkflowUuid));

        const dataSyncDeployments = allDataSyncDeployments.filter(
            (dataSyncDeployment) => +dataSyncDeployment.id === projectDeployment.id
        );

        const dataSyncWorkflowIds = new Set(
            dataSyncDeployments.map((dataSyncDeployment) => dataSyncDeployment.workflowId)
        );
        const dataSyncWorkflowUuids = new Set(dataSyncs.map((dataSync) => dataSync.projectWorkflowUuid));

        const projectDeploymentWorkflows = projectDeployment.projectDeploymentWorkflows ?? [];

        const agentWorkflows = projectDeploymentWorkflows.filter(
            ({workflowId, workflowUuid}) =>
                agentWorkflowIds.has(workflowId!) || (!!workflowUuid && agentWorkflowUuids.has(workflowUuid))
        );

        const dataSyncWorkflows = projectDeploymentWorkflows.filter(
            ({workflowId, workflowUuid}) =>
                dataSyncWorkflowIds.has(workflowId!) || (!!workflowUuid && dataSyncWorkflowUuids.has(workflowUuid))
        );

        const workflows = projectDeploymentWorkflows.filter(
            (workflow) => !agentWorkflows.includes(workflow) && !dataSyncWorkflows.includes(workflow)
        );

        return {agentDeployments, agentWorkflows, dataSyncDeployments, dataSyncWorkflows, workflows};
    }, [agents, allAgentDeployments, allDataSyncDeployments, dataSyncs, projectDeployment]);
};

export default useProjectDeploymentContents;
