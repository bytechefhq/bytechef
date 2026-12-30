import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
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

const NO_AGENTS: AppAgentType[] = [];

const useAppWorkflowNames = (workspaceId: string, enabled = true, appAgents: AppAgentType[] = NO_AGENTS) => {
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
        ({label, projectUuid, workflowUuid}) => {
            const workflowItem = workflowItems.find(
                (item) => item.projectUuid === projectUuid && item.value === workflowUuid
            );

            if (workflowItem) {
                return workflowItem.label;
            }

            const appAgent = appAgents.find(
                (agent) => agent.projectUuid === projectUuid && agent.workflowUuid === workflowUuid
            );

            const projectName =
                projects?.find((project) => project.uuid === projectUuid)?.name ?? appAgent?.projectName;

            return `${projectName ?? projectUuid} / ${appAgent?.abilities.label || label || workflowUuid}`;
        },
        [appAgents, projects, workflowItems]
    );

    return {workflowItems, workflowLabel};
};

export default useAppWorkflowNames;
