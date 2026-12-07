import {Integration, WorkflowApi} from '@/ee/shared/middleware/embedded/configuration';
import {IntegrationWorkflowKeys} from '@/ee/shared/queries/embedded/integrationWorkflows.queries';
import useNavigateInDevelopment from '@/shared/hooks/useNavigateInDevelopment';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {toast} from 'sonner';

export default function useOpenInEmbeddedEditor() {
    const navigateInDevelopment = useNavigateInDevelopment();
    const queryClient = useQueryClient();

    const openAutomation = useCallback(
        (workflowUuid?: string) => {
            if (!workflowUuid) {
                toast('The project has no workflows to open.');

                return;
            }

            void navigateInDevelopment(`/embedded/automations/${workflowUuid}/editor`);
        },
        [navigateInDevelopment]
    );

    const openIntegration = useCallback(
        (integration: Integration) => {
            const firstIntegrationWorkflowId = integration.integrationWorkflowIds?.[0];

            if (integration.id == null || firstIntegrationWorkflowId == null) {
                toast('The integration has no workflows to open.');

                return;
            }

            void navigateInDevelopment(
                `/embedded/integrations/${integration.id}/integration-workflows/${firstIntegrationWorkflowId}`
            );
        },
        [navigateInDevelopment]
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

                void navigateInDevelopment(
                    `/embedded/integrations/${integrationId}/integration-workflows/${matchingWorkflow.integrationWorkflowId}`
                );
            } catch {
                return;
            }
        },
        [navigateInDevelopment, queryClient]
    );

    return {openAutomation, openIntegration, openIntegrationWorkflow};
}
