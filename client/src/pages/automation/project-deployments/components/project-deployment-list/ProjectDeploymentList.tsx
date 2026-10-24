import EmptyList from '@/components/EmptyList';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import useAgentDeployments from '@/pages/automation/project-deployments/hooks/useAgentDeployments';
import useDataSyncDeployments from '@/pages/automation/project-deployments/hooks/useDataSyncDeployments';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import {Project, ProjectDeployment, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {WorkflowIcon} from 'lucide-react';
import {useCallback, useEffect, useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import ProjectDeploymentAgentList from '../project-deployment-agent-list/ProjectDeploymentAgentList';
import {ProjectDeploymentAgentType} from '../project-deployment-agent-list/ProjectDeploymentAgentListItem';
import ProjectDeploymentDataSyncList from '../project-deployment-data-sync-list/ProjectDeploymentDataSyncList';
import {ProjectDeploymentDataSyncType} from '../project-deployment-data-sync-list/ProjectDeploymentDataSyncListItem';
import ProjectDeploymentWorkflowList from '../project-deployment-workflow-list/ProjectDeploymentWorkflowList';
import ProjectDeploymentListItem from './ProjectDeploymentListItem';

export type ProjectDeploymentListTabType = 'agents' | 'dataSyncs' | 'workflows';

interface ProjectDeploymentListProps {
    arrivedDeploymentId?: number;
    componentDefinitions?: ComponentDefinitionBasic[];
    defaultActiveTab?: ProjectDeploymentListTabType;
    divided?: boolean;
    expandAll?: boolean;
    hideOpenWorkflowInProject?: boolean;
    newlyCreatedDeploymentId?: number;
    project: Project;
    projectDeployments: ProjectDeployment[];
    showTags?: boolean;
    tags: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

const ProjectDeploymentList = ({
    arrivedDeploymentId,
    componentDefinitions,
    defaultActiveTab = 'workflows',
    divided = false,
    expandAll = false,
    hideOpenWorkflowInProject,
    newlyCreatedDeploymentId,
    project,
    projectDeployments,
    showTags,
    tags,
    taskDispatcherDefinitions,
}: ProjectDeploymentListProps) => {
    const [activeTabByProjectDeploymentId, setActiveTabByProjectDeploymentId] = useState<
        Record<number, ProjectDeploymentListTabType>
    >({});
    const [openCollapsibles, setOpenCollapsibles] = useState<Set<number>>(
        () =>
            new Set(
                expandAll
                    ? projectDeployments
                          .map((projectDeployment) => projectDeployment.id)
                          .filter((projectDeploymentId): projectDeploymentId is number => projectDeploymentId != null)
                    : []
            )
    );

    const projectDeploymentMap = useProjectDeploymentsEnabledStore(({projectDeploymentMap}) => projectDeploymentMap);

    const {agents} = useAgents();
    const {agentDeployments} = useAgentDeployments();
    const {dataSyncs} = useDataSyncs();
    const {dataSyncDeployments} = useDataSyncDeployments();

    const agentWorkflowUuids = useMemo(() => new Set(agents.map((agent) => agent.projectWorkflowUuid)), [agents]);

    const dataSyncWorkflowUuids = useMemo(
        () => new Set(dataSyncs.map((dataSync) => dataSync.projectWorkflowUuid)),
        [dataSyncs]
    );

    const agentDeploymentsByProjectDeploymentId = useMemo(() => {
        const agentDeploymentsMap = new Map<number, ProjectDeploymentAgentType[]>();

        for (const agentDeployment of agentDeployments) {
            const projectDeploymentId = +agentDeployment.id;

            agentDeploymentsMap.set(projectDeploymentId, [
                ...(agentDeploymentsMap.get(projectDeploymentId) || []),
                agentDeployment,
            ]);
        }

        return agentDeploymentsMap;
    }, [agentDeployments]);

    const dataSyncDeploymentsByProjectDeploymentId = useMemo(() => {
        const dataSyncDeploymentsMap = new Map<number, ProjectDeploymentDataSyncType[]>();

        for (const dataSyncDeployment of dataSyncDeployments) {
            const projectDeploymentId = +dataSyncDeployment.id;

            dataSyncDeploymentsMap.set(projectDeploymentId, [
                ...(dataSyncDeploymentsMap.get(projectDeploymentId) || []),
                dataSyncDeployment,
            ]);
        }

        return dataSyncDeploymentsMap;
    }, [dataSyncDeployments]);

    const handleOpenChange = useCallback((open: boolean, projectDeploymentId: number) => {
        setOpenCollapsibles((prev) => {
            const projectDeploymentSet = new Set(prev);

            if (open) {
                projectDeploymentSet.add(projectDeploymentId);
            } else {
                projectDeploymentSet.delete(projectDeploymentId);
            }
            return projectDeploymentSet;
        });
    }, []);

    useEffect(() => {
        if (newlyCreatedDeploymentId) {
            setOpenCollapsibles((prev) => new Set([...prev, newlyCreatedDeploymentId]));
        }
    }, [newlyCreatedDeploymentId]);

    useEffect(() => {
        setActiveTabByProjectDeploymentId({});
    }, [defaultActiveTab]);

    return (
        <div className={divided ? 'divide-y divide-stroke-neutral-primary' : undefined}>
            {projectDeployments.map((projectDeployment) => {
                const projectTagIds = projectDeployment.tags?.map((tag) => tag.id);

                if (!project || !project.id) {
                    return <></>;
                }

                const projectDeploymentAgents = agentDeploymentsByProjectDeploymentId.get(projectDeployment.id!) || [];
                const projectDeploymentDataSyncs =
                    dataSyncDeploymentsByProjectDeploymentId.get(projectDeployment.id!) || [];

                const agentWorkflowIds = new Set(
                    projectDeploymentAgents.flatMap((agentDeployment) =>
                        agentDeployment.workflows.map((workflow) => workflow.workflowId)
                    )
                );

                const dataSyncWorkflowIds = new Set(
                    projectDeploymentDataSyncs.map((dataSyncDeployment) => dataSyncDeployment.workflowId)
                );

                const projectDeploymentWorkflows = projectDeployment.projectDeploymentWorkflows || [];

                const ordinaryProjectDeploymentWorkflows = projectDeploymentWorkflows.filter(
                    (projectDeploymentWorkflow) =>
                        !agentWorkflowIds.has(projectDeploymentWorkflow.workflowId!) &&
                        !(
                            projectDeploymentWorkflow.workflowUuid &&
                            agentWorkflowUuids.has(projectDeploymentWorkflow.workflowUuid)
                        ) &&
                        !dataSyncWorkflowIds.has(projectDeploymentWorkflow.workflowId!) &&
                        !(
                            projectDeploymentWorkflow.workflowUuid &&
                            dataSyncWorkflowUuids.has(projectDeploymentWorkflow.workflowUuid)
                        )
                );

                const activeTab = activeTabByProjectDeploymentId[projectDeployment.id!] || defaultActiveTab;

                return (
                    <Collapsible
                        className={twMerge(
                            divided ? 'group' : 'group mb-2 rounded border border-border/50 last:mb-0',
                            'transition-colors',
                            projectDeployment.id === arrivedDeploymentId &&
                                'border-stroke-brand-secondary bg-surface-brand-secondary'
                        )}
                        data-list-arrival={projectDeployment.id === arrivedDeploymentId || undefined}
                        key={projectDeployment.id}
                        onOpenChange={(open) => handleOpenChange(open, projectDeployment.id!)}
                        open={openCollapsibles.has(projectDeployment.id!)}
                    >
                        <ProjectDeploymentListItem
                            key={projectDeployment.id}
                            projectDeployment={projectDeployment}
                            remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                            showTags={showTags}
                        />

                        <CollapsibleContent className="pl-8">
                            <Tabs
                                className="px-3 py-2"
                                onValueChange={(value) =>
                                    setActiveTabByProjectDeploymentId((previous) => ({
                                        ...previous,
                                        [projectDeployment.id!]: value as ProjectDeploymentListTabType,
                                    }))
                                }
                                value={activeTab}
                            >
                                <TabsList>
                                    <TabsTrigger value="workflows">
                                        Workflows ({ordinaryProjectDeploymentWorkflows.length})
                                    </TabsTrigger>

                                    <TabsTrigger value="agents">Agents ({projectDeploymentAgents.length})</TabsTrigger>

                                    <TabsTrigger value="dataSyncs">
                                        Data Syncs ({projectDeploymentDataSyncs.length})
                                    </TabsTrigger>
                                </TabsList>

                                <TabsContent value="workflows">
                                    {ordinaryProjectDeploymentWorkflows.length > 0 ? (
                                        <ProjectDeploymentWorkflowList
                                            componentDefinitions={componentDefinitions}
                                            environmentId={projectDeployment.environmentId!}
                                            hideOpenInProject={hideOpenWorkflowInProject}
                                            projectDeploymentEnabled={
                                                projectDeploymentMap.has(projectDeployment.id!)
                                                    ? projectDeploymentMap.get(projectDeployment.id!)!
                                                    : projectDeployment.enabled!
                                            }
                                            projectDeploymentId={projectDeployment.id!}
                                            projectDeploymentWorkflows={ordinaryProjectDeploymentWorkflows}
                                            projectId={project.id}
                                            projectName={project.name}
                                            projectVersion={projectDeployment.projectVersion!}
                                            taskDispatcherDefinitions={taskDispatcherDefinitions}
                                        />
                                    ) : (
                                        <div className="flex justify-center py-8">
                                            <EmptyList
                                                icon={<WorkflowIcon className="size-24 text-stroke-neutral-tertiary" />}
                                                message="This deployment has no workflows."
                                                title="No Workflows"
                                            />
                                        </div>
                                    )}
                                </TabsContent>

                                <TabsContent value="agents">
                                    <ProjectDeploymentAgentList
                                        agentDeployments={projectDeploymentAgents}
                                        projectDeploymentWorkflows={projectDeploymentWorkflows}
                                    />
                                </TabsContent>

                                <TabsContent value="dataSyncs">
                                    <ProjectDeploymentDataSyncList
                                        dataSyncDeployments={projectDeploymentDataSyncs}
                                        projectDeploymentWorkflows={projectDeploymentWorkflows}
                                    />
                                </TabsContent>
                            </Tabs>
                        </CollapsibleContent>
                    </Collapsible>
                );
            })}
        </div>
    );
};

export default ProjectDeploymentList;
