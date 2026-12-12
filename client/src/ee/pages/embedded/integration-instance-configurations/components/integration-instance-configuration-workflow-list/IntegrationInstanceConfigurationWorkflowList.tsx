import {Skeleton} from '@/components/ui/skeleton';
import IntegrationInstanceConfigurationWorkflowListItem from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowListItem';
import {IntegrationInstanceConfigurationWorkflow} from '@/ee/shared/middleware/embedded/configuration';
import {useGetIntegrationVersionWorkflowsQuery} from '@/ee/shared/queries/embedded/integrationWorkflows.queries';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';

const IntegrationInstanceConfigurationWorkflowList = ({
    componentDefinitions,
    componentName,
    hideTitle = false,
    integrationId,
    integrationInstanceConfigurationId,
    integrationInstanceConfigurationName,
    integrationInstanceConfigurationWorkflows,
    integrationVersion,
    mcpWorkflowIds,
    showOpenInIntegration = false,
    taskDispatcherDefinitions,
}: {
    componentDefinitions?: ComponentDefinitionBasic[];
    componentName: string;
    hideTitle?: boolean;
    integrationId: number;
    integrationInstanceConfigurationId: number;
    integrationInstanceConfigurationName?: string;
    integrationInstanceConfigurationWorkflows?: Array<IntegrationInstanceConfigurationWorkflow>;
    integrationVersion: number;
    mcpWorkflowIds?: Set<string>;
    showOpenInIntegration?: boolean;
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}) => {
    const {data: workflows, isLoading: isIntegrationWorkflowsLoading} = useGetIntegrationVersionWorkflowsQuery(
        integrationId,
        integrationVersion
    );

    const workflowComponentDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    } = {};

    const workflowTaskDispatcherDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    } = {};

    const hasConfiguredWorkflows = !!workflows?.some((workflow) =>
        integrationInstanceConfigurationWorkflows?.some(
            (integrationInstanceConfigurationWorkflow) =>
                integrationInstanceConfigurationWorkflow.workflowId === workflow.id
        )
    );

    if (!isIntegrationWorkflowsLoading && !hasConfiguredWorkflows) {
        return null;
    }

    return !componentDefinitions || !taskDispatcherDefinitions || isIntegrationWorkflowsLoading ? (
        <div className="space-y-3 py-2">
            <Skeleton className="h-5 w-40" />

            {[1, 2].map((value) => (
                <div className="flex items-center space-x-4" key={value}>
                    <Skeleton className="h-4 w-80" />

                    <div className="flex w-60 items-center space-x-1">
                        <Skeleton className="h-6 w-7 rounded-full" />

                        <Skeleton className="size-7 rounded-full" />

                        <Skeleton className="size-7 rounded-full" />
                    </div>

                    <Skeleton className="h-4 flex-1" />
                </div>
            ))}
        </div>
    ) : (
        <div className={hideTitle ? undefined : 'pt-3 pb-2'}>
            {!hideTitle && (
                <h3 className="flex justify-start px-3 text-sm font-semibold text-content-neutral-tertiary uppercase">
                    Workflows
                </h3>
            )}

            <ul className="divide-y divide-stroke-neutral-primary">
                {workflows
                    ?.sort((a, b) => a.label!.localeCompare(b.label!))
                    .map((workflow) => {
                        const componentNames = [
                            ...(workflow.workflowTriggerComponentNames ?? []),
                            ...(workflow.workflowTaskComponentNames ?? []),
                        ];

                        componentNames?.forEach((componentName) => {
                            if (!workflowComponentDefinitions[componentName]) {
                                workflowComponentDefinitions[componentName] = componentDefinitions?.find(
                                    (componentDefinition) => componentDefinition.name === componentName
                                );
                            }

                            if (!workflowTaskDispatcherDefinitions[componentName]) {
                                workflowTaskDispatcherDefinitions[componentName] = taskDispatcherDefinitions?.find(
                                    (taskDispatcherDefinition) => taskDispatcherDefinition.name === componentName
                                );
                            }
                        });

                        const filteredComponentNames = componentNames?.filter(
                            (item, index) => componentNames?.indexOf(item) === index
                        );

                        const integrationInstanceConfigurationWorkflow =
                            integrationInstanceConfigurationWorkflows?.find(
                                (integrationInstanceConfigurationWorkflow) =>
                                    integrationInstanceConfigurationWorkflow.workflowId === workflow?.id
                            );

                        if (!integrationInstanceConfigurationWorkflow) {
                            return <></>;
                        }

                        return (
                            <IntegrationInstanceConfigurationWorkflowListItem
                                componentName={componentName}
                                filteredComponentNames={filteredComponentNames}
                                integrationId={integrationId}
                                integrationInstanceConfigurationId={integrationInstanceConfigurationId}
                                integrationInstanceConfigurationName={integrationInstanceConfigurationName}
                                integrationInstanceConfigurationWorkflow={integrationInstanceConfigurationWorkflow}
                                integrationVersion={integrationVersion}
                                isMcpWorkflow={mcpWorkflowIds?.has(workflow.id!) ?? false}
                                key={workflow.id}
                                showOpenInIntegration={showOpenInIntegration}
                                workflow={workflow}
                                workflowComponentDefinitions={workflowComponentDefinitions}
                                workflowTaskDispatcherDefinitions={workflowTaskDispatcherDefinitions}
                            />
                        );
                    })}
            </ul>
        </div>
    );
};

export default IntegrationInstanceConfigurationWorkflowList;
