import CodeWorkflowSourceEditor from '@/pages/platform/code-workflow/CodeWorkflowSourceEditor';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {
    useAutomationProjectCodeWorkflowSourceQuery,
    useUpdateAutomationProjectCodeWorkflowSourceMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect} from 'react';

interface AutomationProjectCodeWorkflowDetailProps {
    automationProjectId: string;
    headerless?: boolean;
    invalidateWorkflowQueries?: () => void;
    language: string;
    onCopilotClick?: () => void;
    onTestConfigurationClick?: () => void;
    testConfigurationDisabled?: boolean;
    workflowId?: string;
}

const AutomationProjectCodeWorkflowDetail = ({
    automationProjectId,
    headerless,
    invalidateWorkflowQueries,
    language,
    onCopilotClick,
    onTestConfigurationClick,
    testConfigurationDisabled,
    workflowId,
}: AutomationProjectCodeWorkflowDetailProps) => {
    const queryClient = useQueryClient();

    const {
        data: sourceData,
        error: sourceError,
        isLoading: sourceLoading,
    } = useAutomationProjectCodeWorkflowSourceQuery({automationProjectId}, {enabled: !!automationProjectId});

    const updateAutomationProjectCodeWorkflowSourceMutation = useUpdateAutomationProjectCodeWorkflowSourceMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['automationProjectCodeWorkflowSource']});
            void queryClient.invalidateQueries({queryKey: ['automationProjects']});

            invalidateWorkflowQueries?.();
        },
    });

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.CODE_WORKFLOW_EMBEDDED_AUTOMATION, () => {
            void queryClient.invalidateQueries({queryKey: ['automationProjectCodeWorkflowSource']});
            void queryClient.invalidateQueries({queryKey: ['automationProjects']});

            invalidateWorkflowQueries?.();
        });
    }, [invalidateWorkflowQueries, queryClient]);

    return (
        <CodeWorkflowSourceEditor
            embedded
            error={sourceError}
            headerless={headerless}
            isLoading={sourceLoading}
            isSaving={updateAutomationProjectCodeWorkflowSourceMutation.isPending}
            language={language}
            onCopilotClick={onCopilotClick}
            onSave={(content) =>
                updateAutomationProjectCodeWorkflowSourceMutation.mutateAsync({
                    automationProjectId,
                    content,
                })
            }
            onTestConfigurationClick={onTestConfigurationClick}
            source={sourceData?.automationProjectCodeWorkflowSource.content}
            testConfigurationDisabled={testConfigurationDisabled}
            workflowId={workflowId}
        />
    );
};

export default AutomationProjectCodeWorkflowDetail;
