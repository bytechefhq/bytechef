import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import useDataSyncDeployments from '@/pages/automation/project-deployments/hooks/useDataSyncDeployments';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {useMemo} from 'react';

const useProjectDeploymentContents = (projectDeployment: ProjectDeployment) => {
    const {dataSyncs} = useDataSyncs();
    const {dataSyncDeployments: allDataSyncDeployments} = useDataSyncDeployments();

    return useMemo(() => {
        const dataSyncDeployments = allDataSyncDeployments.filter(
            (dataSyncDeployment) => +dataSyncDeployment.id === projectDeployment.id
        );

        const dataSyncWorkflowIds = new Set(
            dataSyncDeployments.map((dataSyncDeployment) => dataSyncDeployment.workflowId)
        );
        const dataSyncWorkflowUuids = new Set(dataSyncs.map((dataSync) => dataSync.projectWorkflowUuid));

        const projectDeploymentWorkflows = projectDeployment.projectDeploymentWorkflows ?? [];

        const dataSyncWorkflows = projectDeploymentWorkflows.filter(
            ({workflowId, workflowUuid}) =>
                dataSyncWorkflowIds.has(workflowId!) || (!!workflowUuid && dataSyncWorkflowUuids.has(workflowUuid))
        );

        const workflows = projectDeploymentWorkflows.filter((workflow) => !dataSyncWorkflows.includes(workflow));

        return {dataSyncDeployments, dataSyncWorkflows, workflows};
    }, [allDataSyncDeployments, dataSyncs, projectDeployment]);
};

export default useProjectDeploymentContents;
