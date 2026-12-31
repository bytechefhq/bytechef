import DeploymentRow from '@/pages/automation/project-deployments2/components/DeploymentRow';
import {useLatestPublishedVersions} from '@/pages/automation/project-deployments2/hooks/useLatestPublishedVersions';
import {getDeploymentAttention} from '@/pages/automation/project-deployments2/utils/deploymentStatus';
import {ProjectBasic, ProjectDeployment, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface ProjectDeploymentRowsProps {
    componentDefinitions?: ComponentDefinitionBasic[];
    embedded?: boolean;
    expandAll?: boolean;
    expandedProjectDeploymentId?: number;
    hideOpenWorkflowInProject?: boolean;
    project: Pick<ProjectBasic, 'id' | 'name'>;
    projectDeployments: ProjectDeployment[];
    tags?: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

const ProjectDeploymentRows = ({
    componentDefinitions,
    embedded = true,
    expandAll = false,
    expandedProjectDeploymentId,
    hideOpenWorkflowInProject,
    project,
    projectDeployments,
    tags,
    taskDispatcherDefinitions,
}: ProjectDeploymentRowsProps) => {
    const [closedDeploymentIds, setClosedDeploymentIds] = useState<Set<number>>(() => new Set());
    const [openedDeploymentIds, setOpenedDeploymentIds] = useState<Set<number>>(
        () => new Set(expandedProjectDeploymentId !== undefined ? [expandedProjectDeploymentId] : [])
    );

    const latestPublishedVersions = useLatestPublishedVersions(projectDeployments);

    const isOpen = (projectDeploymentId: number) =>
        expandAll ? !closedDeploymentIds.has(projectDeploymentId) : openedDeploymentIds.has(projectDeploymentId);

    const handleOpenChange = (projectDeploymentId: number, open: boolean) => {
        const updateIds = (previousIds: Set<number>, include: boolean) => {
            const nextIds = new Set(previousIds);

            if (include) {
                nextIds.add(projectDeploymentId);
            } else {
                nextIds.delete(projectDeploymentId);
            }

            return nextIds;
        };

        setClosedDeploymentIds((previousIds) => updateIds(previousIds, !open));
        setOpenedDeploymentIds((previousIds) => updateIds(previousIds, open));
    };

    return (
        <ul
            aria-label="Deployments"
            className={twMerge(
                '@container/list2',
                !embedded && 'shrink-0 overflow-hidden rounded-md border border-stroke-neutral-secondary'
            )}
        >
            {projectDeployments.map((projectDeployment) => {
                const projectTagIds = projectDeployment.tags?.map((tag) => tag.id);

                return (
                    <DeploymentRow
                        attention={getDeploymentAttention(projectDeployment)}
                        componentDefinitions={componentDefinitions}
                        embedded={embedded}
                        hideOpenWorkflowInProject={hideOpenWorkflowInProject}
                        key={projectDeployment.id}
                        latestPublishedVersion={
                            projectDeployment.projectId !== undefined
                                ? latestPublishedVersions.get(projectDeployment.projectId)
                                : undefined
                        }
                        nested
                        onOpenChange={(open) => handleOpenChange(projectDeployment.id!, open)}
                        open={isOpen(projectDeployment.id!)}
                        project={project}
                        projectDeployment={projectDeployment}
                        remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                    />
                );
            })}
        </ul>
    );
};

export default ProjectDeploymentRows;
