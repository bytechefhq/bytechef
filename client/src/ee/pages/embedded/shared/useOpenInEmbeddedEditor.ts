import {Integration, WorkflowApi} from '@/ee/shared/middleware/embedded/configuration';
import {IntegrationWorkflowKeys} from '@/ee/shared/queries/embedded/integrationWorkflows.queries';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {toast} from 'sonner';

export default function useOpenInEmbeddedEditor() {
    const navigateInEnvironment = useNavigateInEnvironment();
    const queryClient = useQueryClient();

    const openAutomation = useCallback(
        (workflowUuid?: string) => {
            if (!workflowUuid) {
                toast('The project has no workflows to open.');

                return;
            }

            navigateInEnvironment(DEVELOPMENT_ENVIRONMENT, `/embedded/automations/${workflowUuid}/editor`);
        },
        [navigateInEnvironment]
    );

    const openIntegration = useCallback(
        (integration: Integration) => {
            const firstIntegrationWorkflowId = integration.integrationWorkflowIds?.[0];

            if (integration.id == null || firstIntegrationWorkflowId == null) {
                toast('The integration has no workflows to open.');

                return;
            }

            navigateInEnvironment(
                DEVELOPMENT_ENVIRONMENT,
                `/embedded/integrations/${integration.id}/integration-workflows/${firstIntegrationWorkflowId}`
            );
        },
        [navigateInEnvironment]
    );

    const openIntegrationWorkflow = useCallback(
        async (integrationId: number, workflowUuid?: string) => {
            try {
                const integrationWorkflows = await queryClient.query({
                    queryFn: () => new WorkflowApi().getIntegrationWorkflows({id: integrationId}),
                    queryKey: IntegrationWorkflowKeys.integrationWorkflows(integrationId),
                });

                const matchingWorkflow = integrationWorkflows.find(
                    (integrationWorkflow) => workflowUuid != null && integrationWorkflow.workflowUuid === workflowUuid
                );

                if (matchingWorkflow?.integrationWorkflowId == null) {
                    toast('This workflow no longer exists in the latest integration version.');

                    return;
                }

                navigateInEnvironment(
                    DEVELOPMENT_ENVIRONMENT,
                    `/embedded/integrations/${integrationId}/integration-workflows/${matchingWorkflow.integrationWorkflowId}`
                );
            } catch {
                return;
            }
        },
        [navigateInEnvironment, queryClient]
    );

    return {openAutomation, openIntegration, openIntegrationWorkflow};
}
