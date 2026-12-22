import {AppWorkflowLabelResolverType} from '@/pages/automation/apps/utils/appNeeds';
import {useGetWorkspaceWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useCallback, useMemo} from 'react';

export interface AppWorkflowItemI {
    [key: string]: string;
    label: string;
    projectUuid: string;
    value: string;
}

const useAppWorkflowNames = (workspaceId: string, enabled = true) => {
    const {data: projects} = useGetWorkspaceProjectsQuery({id: Number(workspaceId)}, enabled);

    const {data: workflows} = useGetWorkspaceWorkflowsQuery(Number(workspaceId), enabled);

    const workflowItems = useMemo<AppWorkflowItemI[]>(
        () =>
            (workflows ?? []).flatMap((workflow) => {
                const project = projects?.find((workspaceProject) =>
                    workspaceProject.projectWorkflowIds?.includes(workflow.projectWorkflowId!)
                );

                return project?.uuid && workflow.workflowUuid
                    ? [
                          {
                              label: `${project.name} / ${workflow.label}`,
                              projectUuid: project.uuid,
                              value: workflow.workflowUuid,
                          },
                      ]
                    : [];
            }),
        [projects, workflows]
    );

    const workflowLabel = useCallback<AppWorkflowLabelResolverType>(
        ({projectUuid, workflowUuid}) => {
            const workflowItem = workflowItems.find(
                (item) => item.projectUuid === projectUuid && item.value === workflowUuid
            );

            if (workflowItem) {
                return workflowItem.label;
            }

            const projectName = projects?.find((project) => project.uuid === projectUuid)?.name;

            return `${projectName ?? projectUuid} / ${workflowUuid}`;
        },
        [projects, workflowItems]
    );

    return {workflowItems, workflowLabel};
};

export default useAppWorkflowNames;
