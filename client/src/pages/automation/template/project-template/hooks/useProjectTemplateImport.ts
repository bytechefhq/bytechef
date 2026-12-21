import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {TemplateSource, useImportProjectTemplateMutation} from '@/shared/middleware/graphql';
import {useGetUserWorkspacesQuery} from '@/shared/queries/automation/workspaces.queries';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

interface UseProjectTemplateImportPropsI {
    projectName?: string;
    source: TemplateSource;
    templateId: string;
    workflowCount: number;
}

/**
 * Imports a project template into the current workspace: names that workspace for the page to show before the
 * import, confirms the created project by name, and opens the Projects list with the new project expanded.
 */
export const useProjectTemplateImport = ({
    projectName,
    source,
    templateId,
    workflowCount,
}: UseProjectTemplateImportPropsI) => {
    const account = useAuthenticationStore((state) => state.account);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {captureProjectCreatedFromTemplate, captureProjectWorkflowCreatedFromTemplate} = useAnalytics();
    const navigate = useNavigate();

    const {data: workspaces} = useGetUserWorkspacesQuery(account?.id ?? 0, !!account);

    const importProjectTemplateMutation = useImportProjectTemplateMutation({
        onSuccess: ({importProjectTemplate: newProjectId}) => {
            captureProjectCreatedFromTemplate();

            for (let workflowIndex = 0; workflowIndex < workflowCount; workflowIndex++) {
                captureProjectWorkflowCreatedFromTemplate();
            }

            const workflowsCreated = workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`;

            toast(
                projectName
                    ? `Project "${projectName}" created with ${workflowsCreated}.`
                    : `Project created with ${workflowsCreated}.`
            );

            void navigate('/automation/projects', {state: {newlyCreatedProjectId: Number(newProjectId)}});
        },
    });

    const currentWorkspaceName = workspaces?.find((workspace) => workspace.id === currentWorkspaceId)?.name;

    const importProjectTemplate = () =>
        importProjectTemplateMutation.mutate({
            id: templateId,
            source,
            workspaceId: currentWorkspaceId?.toString() ?? '',
        });

    return {
        currentWorkspaceName,
        importPending: importProjectTemplateMutation.isPending,
        importProjectTemplate,
    };
};
