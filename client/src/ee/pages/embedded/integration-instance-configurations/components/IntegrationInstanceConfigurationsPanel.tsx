import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import LoadingIcon from '@/components/LoadingIcon';
import IntegrationInstanceConfigurationDialog from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog';
import IntegrationInstanceConfigurationList from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/IntegrationInstanceConfigurationList';
import IntegrationPublishDialog from '@/ee/pages/embedded/integrations/components/IntegrationPublishDialog';
import {isIntegrationConfigurable} from '@/ee/pages/embedded/shared/integrationPublication';
import {Integration, IntegrationInstanceConfiguration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetIntegrationInstanceConfigurationTagsQuery} from '@/ee/shared/queries/embedded/integrationInstanceConfigurationTags.queries';
import {useGetIntegrationInstanceConfigurationsQuery} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import PublishButton from '@/shared/components/PublishButton';
import WorkflowGroupCardSkeleton from '@/shared/components/WorkflowGroupCardSkeleton';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {AlertTriangleIcon, SendIcon, Settings2Icon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';

export interface IntegrationInstanceConfigurationsRenderContextI {
    componentDefinitions?: ComponentDefinitionBasic[];
    tags?: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

interface IntegrationInstanceConfigurationsPanelProps {
    enabled: boolean;
    integration: Integration;
    renderConfigurations?: (
        integrationInstanceConfigurations: IntegrationInstanceConfiguration[],
        context: IntegrationInstanceConfigurationsRenderContextI
    ) => ReactNode;
}

const IntegrationInstanceConfigurationsPanel = ({
    enabled,
    integration,
    renderConfigurations,
}: IntegrationInstanceConfigurationsPanelProps) => {
    const [showPublishIntegrationDialog, setShowPublishIntegrationDialog] = useState(false);

    const canCreateConfiguration = useHasEmbeddedScope(
        'INTEGRATION_INSTANCE_CONFIGURATION_CREATE',
        DEVELOPMENT_ENVIRONMENT
    );
    const canEditIntegration = useHasEmbeddedScope('WORKFLOW_EDIT', UNION_ENVIRONMENT_ID);
    const canPublishIntegrationScope = useHasEmbeddedScope('INTEGRATION_PUBLISH', UNION_ENVIRONMENT_ID);

    const {
        data: integrationInstanceConfigurations,
        error: integrationInstanceConfigurationsError,
        isLoading: integrationInstanceConfigurationsIsLoading,
        refetch: refetchIntegrationInstanceConfigurations,
    } = useGetIntegrationInstanceConfigurationsQuery(
        {
            environmentId: DEVELOPMENT_ENVIRONMENT,
            integrationId: integration.id,
        },
        enabled && !!integration.id
    );

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery(
        {
            actionDefinitions: true,
            triggerDefinitions: true,
        },
        enabled
    );

    const {data: tags} = useGetIntegrationInstanceConfigurationTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const sortedIntegrationInstanceConfigurations = useMemo(
        () =>
            [...(integrationInstanceConfigurations ?? [])].sort(
                (integrationInstanceConfiguration, otherIntegrationInstanceConfiguration) =>
                    (integrationInstanceConfiguration.name ?? '').localeCompare(
                        otherIntegrationInstanceConfiguration.name ?? ''
                    )
            ),
        [integrationInstanceConfigurations]
    );

    const isConfigurable = isIntegrationConfigurable(integration);

    const integrationInstanceConfigurationsLoadFailed =
        !!integrationInstanceConfigurationsError && integrationInstanceConfigurations === undefined;

    const knownIntegrationInstanceConfigurationCount = integration.developmentConfigurationCount;

    return (
        <>
            {integrationInstanceConfigurationsIsLoading && knownIntegrationInstanceConfigurationCount === 0 && (
                <div className="flex items-center justify-center py-6">
                    <LoadingIcon />
                </div>
            )}

            {integrationInstanceConfigurationsIsLoading && knownIntegrationInstanceConfigurationCount !== 0 && (
                <WorkflowGroupCardSkeleton
                    label="Loading configurations"
                    workflowCount={integration.integrationWorkflowIds?.length ?? 1}
                />
            )}

            {integrationInstanceConfigurationsLoadFailed && (
                <EmptyState
                    actions={
                        <Button
                            label="Retry"
                            onClick={() => void refetchIntegrationInstanceConfigurations()}
                            variant="outline"
                        />
                    }
                    description="The instance configurations of this integration could not be loaded. Please try again."
                    icon={<AlertTriangleIcon />}
                    title="Failed to load configurations"
                />
            )}

            {!integrationInstanceConfigurationsIsLoading &&
                !integrationInstanceConfigurationsLoadFailed &&
                sortedIntegrationInstanceConfigurations.length === 0 &&
                (isConfigurable ? (
                    <EmptyState
                        actions={
                            canCreateConfiguration && (
                                <IntegrationInstanceConfigurationDialog
                                    integrationInstanceConfiguration={
                                        {
                                            environmentId: DEVELOPMENT_ENVIRONMENT,
                                            integrationId: integration.id,
                                        } as IntegrationInstanceConfiguration
                                    }
                                    triggerNode={<Button icon={<Settings2Icon />} label="Configure" />}
                                />
                            )
                        }
                        description="Configure this integration to run its workflows here."
                        icon={<Settings2Icon />}
                        title="No configurations in Development"
                    />
                ) : (
                    <EmptyState
                        actions={
                            canEditIntegration &&
                            canPublishIntegrationScope && (
                                <PublishButton onClick={() => setShowPublishIntegrationDialog(true)} />
                            )
                        }
                        description="Configurations run a published, read-only version of an integration. Publish this integration to create its first version."
                        icon={<SendIcon />}
                        title="Publish the integration to configure it"
                    />
                ))}

            {sortedIntegrationInstanceConfigurations.length > 0 && (
                <WorkflowReadOnlyProvider
                    value={{
                        useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                    }}
                >
                    {renderConfigurations ? (
                        renderConfigurations(sortedIntegrationInstanceConfigurations, {
                            componentDefinitions,
                            tags,
                            taskDispatcherDefinitions,
                        })
                    ) : (
                        <IntegrationInstanceConfigurationList
                            componentDefinitions={componentDefinitions}
                            divided
                            expandAll
                            integration={integration}
                            integrationInstanceConfigurations={sortedIntegrationInstanceConfigurations}
                            showIntegrationIcon={false}
                            showOpenInIntegration
                            showTags={false}
                            tags={tags ?? []}
                            taskDispatcherDefinitions={taskDispatcherDefinitions}
                        />
                    )}
                </WorkflowReadOnlyProvider>
            )}

            {showPublishIntegrationDialog && !!integration.id && (
                <IntegrationPublishDialog
                    integration={integration}
                    onClose={() => setShowPublishIntegrationDialog(false)}
                />
            )}
        </>
    );
};

export default IntegrationInstanceConfigurationsPanel;
