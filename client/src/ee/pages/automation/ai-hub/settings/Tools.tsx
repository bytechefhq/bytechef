import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {useConnectedToolComponents} from '@/ee/pages/automation/ai-hub/hooks/useConnectedToolComponents';
import ToolComponentItem from '@/ee/pages/automation/ai-hub/settings/components/ToolComponentItem';
import ComponentsTabToolbar from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import LazyConnectionDialog from '@/pages/automation/connections2/components/LazyConnectionDialog';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {type Connection} from '@/shared/middleware/automation/configuration';
import {useAiHubDisabledToolsQuery, useUpdateAiHubToolEnabledMutation} from '@/shared/middleware/graphql';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, WrenchIcon} from 'lucide-react';
import {useState} from 'react';

const Tools = () => {
    const [connectionDialogOpen, setConnectionDialogOpen] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const {connectedToolComponents, errors, loading, toolComponents} = useConnectedToolComponents();

    const workspaceId = String(currentWorkspaceId ?? '');

    const {
        data: disabledToolsData,
        error: disabledToolsError,
        isLoading: disabledToolsLoading,
    } = useAiHubDisabledToolsQuery({workspaceId}, {enabled: currentWorkspaceId != null});

    const updateToolEnabledMutation = useUpdateAiHubToolEnabledMutation({
        onSuccess: () => queryClient.invalidateQueries({queryKey: ['aiHubDisabledTools']}),
    });

    const disabledTools = disabledToolsData?.aiHubDisabledTools ?? [];

    return (
        <>
            {connectedToolComponents.length > 0 && (
                <ComponentsTabToolbar>
                    <Button icon={<PlusIcon />} label="Add connection" onClick={() => setConnectionDialogOpen(true)} />
                </ComponentsTabToolbar>
            )}

            <PageLoader
                className="min-h-0 flex-1"
                errors={[...errors, disabledToolsError]}
                loading={loading || disabledToolsLoading}
            >
                {connectedToolComponents.length > 0 ? (
                    <ul className="divide-y rounded-md border">
                        {connectedToolComponents.map((component) => {
                            const componentDisabledTools = disabledTools.filter(
                                (disabledTool) => disabledTool.componentName === component.name
                            );

                            return (
                                <ToolComponentItem
                                    component={component}
                                    disabledToolNames={componentDisabledTools.flatMap(({toolName}) => toolName ?? [])}
                                    enabled={!componentDisabledTools.some(({toolName}) => !toolName)}
                                    key={component.name}
                                    onEnabledChange={(enabled, toolName) =>
                                        updateToolEnabledMutation.mutate({
                                            componentName: component.name,
                                            enabled,
                                            toolName,
                                            workspaceId,
                                        })
                                    }
                                />
                            );
                        })}
                    </ul>
                ) : (
                    <EmptyState
                        actions={<Button label="Add connection" onClick={() => setConnectionDialogOpen(true)} />}
                        description="Connect a component, and the assistant can use its tools in your chats."
                        icon={<WrenchIcon />}
                        title="No tools yet"
                    />
                )}
            </PageLoader>

            {connectionDialogOpen && (
                <LazyConnectionDialog
                    componentDefinitions={toolComponents}
                    connection={{environmentId: currentEnvironmentId} as Connection}
                    connectionTagsQueryKey={ConnectionKeys.connectionTags}
                    connectionsQueryKey={ConnectionKeys.connections}
                    onClose={() => setConnectionDialogOpen(false)}
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                />
            )}
        </>
    );
};

export default Tools;
