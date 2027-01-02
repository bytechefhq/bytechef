import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {Project, ProjectDeployment, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useCallback, useEffect, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import ProjectDeploymentListItem from './ProjectDeploymentListItem';
import ProjectDeploymentTabs, {ProjectDeploymentListTabType} from './ProjectDeploymentTabs';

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
                            <ProjectDeploymentTabs
                                activeTab={activeTabByProjectDeploymentId[projectDeployment.id!]}
                                className="px-3 py-2"
                                componentDefinitions={componentDefinitions}
                                defaultActiveTab={defaultActiveTab}
                                hideOpenWorkflowInProject={hideOpenWorkflowInProject}
                                onActiveTabChange={(activeTab) =>
                                    setActiveTabByProjectDeploymentId((previous) => ({
                                        ...previous,
                                        [projectDeployment.id!]: activeTab,
                                    }))
                                }
                                project={project}
                                projectDeployment={projectDeployment}
                                taskDispatcherDefinitions={taskDispatcherDefinitions}
                            />
                        </CollapsibleContent>
                    </Collapsible>
                );
            })}
        </div>
    );
};

export default ProjectDeploymentList;
