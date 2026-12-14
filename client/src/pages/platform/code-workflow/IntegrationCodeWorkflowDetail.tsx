import CodeWorkflowSourceEditor from '@/pages/platform/code-workflow/CodeWorkflowSourceEditor';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {
    useIntegrationCodeWorkflowSourceQuery,
    useUpdateIntegrationCodeWorkflowSourceMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect} from 'react';

interface IntegrationCodeWorkflowDetailProps {
    headerless?: boolean;
    integrationId: string;
    invalidateWorkflowQueries?: () => void;
    language: string;
    onCopilotClick?: () => void;
    onTestConfigurationClick?: () => void;
    testConfigurationDisabled?: boolean;
    workflowId?: string;
}

const IntegrationCodeWorkflowDetail = ({
    headerless,
    integrationId,
    invalidateWorkflowQueries,
    language,
    onCopilotClick,
    onTestConfigurationClick,
    testConfigurationDisabled,
    workflowId,
}: IntegrationCodeWorkflowDetailProps) => {
    const queryClient = useQueryClient();

    const {
        data: sourceData,
        error: sourceError,
        isLoading: sourceLoading,
    } = useIntegrationCodeWorkflowSourceQuery({integrationId}, {enabled: !!integrationId});

    const updateIntegrationCodeWorkflowSourceMutation = useUpdateIntegrationCodeWorkflowSourceMutation({
        onSuccess: () => {
            queryClient.invalidateQueries({queryKey: ['integrationCodeWorkflowSource', {integrationId}]});
            queryClient.invalidateQueries({queryKey: ['integrations']});

            invalidateWorkflowQueries?.();
        },
    });

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.CODE_WORKFLOW_EMBEDDED, () => {
            void queryClient.invalidateQueries({queryKey: ['integrationCodeWorkflowSource', {integrationId}]});
        });
    }, [integrationId, queryClient]);

    return (
        <CodeWorkflowSourceEditor
            embedded
            error={sourceError}
            headerless={headerless}
            isLoading={sourceLoading}
            isSaving={updateIntegrationCodeWorkflowSourceMutation.isPending}
            language={language}
            onCopilotClick={onCopilotClick}
            onSave={(content) => updateIntegrationCodeWorkflowSourceMutation.mutateAsync({content, integrationId})}
            onTestConfigurationClick={onTestConfigurationClick}
            source={sourceData?.integrationCodeWorkflowSource ?? undefined}
            testConfigurationDisabled={testConfigurationDisabled}
            workflowId={workflowId}
        />
    );
};

export default IntegrationCodeWorkflowDetail;
