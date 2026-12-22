import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useTemplateImportRefusal} from '@/pages/automation/template/hooks/useTemplateImportRefusal';
import {TemplateContentI, getContentLabel} from '@/pages/automation/template/utils/templateContents';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {TemplateSource, useImportProjectTemplateMutation} from '@/shared/middleware/graphql';
import {useGetUserWorkspacesQuery} from '@/shared/queries/automation/workspaces.queries';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

interface UseProjectTemplateImportPropsI {
    contents?: TemplateContentI[];
    projectName?: string;
    source: TemplateSource;
    templateId: string;
    workflowCount: number;
}

const getCreatedLabel = (workflowCount: number, contents: TemplateContentI[]) => {
    const labels = contents.map(getContentLabel);

    if (workflowCount > 0) {
        labels.unshift(workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`);
    }

    if (labels.length < 2) {
        return labels.length === 1 ? `created with ${labels[0]}` : 'created';
    }

    return `created with ${labels.slice(0, -1).join(', ')} and ${labels[labels.length - 1]}`;
};

/**
 * Imports a project template into the current workspace: names that workspace for the page to show before the
 * import, confirms the created project by name, and opens the Projects list with the new project expanded.
 */
export const useProjectTemplateImport = ({
    contents = [],
    projectName,
    source,
    templateId,
    workflowCount,
}: UseProjectTemplateImportPropsI) => {
    const account = useAuthenticationStore((state) => state.account);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {captureProjectCreatedFromTemplate, captureProjectWorkflowCreatedFromTemplate} = useAnalytics();
    const navigate = useNavigate();

    const importRefusal = useTemplateImportRefusal({contents, workflowCount});

    const {data: workspaces} = useGetUserWorkspacesQuery(account?.id ?? 0, !!account);

    const importProjectTemplateMutation = useImportProjectTemplateMutation({
        onSuccess: ({importProjectTemplate: newProjectId}) => {
            captureProjectCreatedFromTemplate();

            for (let workflowIndex = 0; workflowIndex < workflowCount; workflowIndex++) {
                captureProjectWorkflowCreatedFromTemplate();
            }

            const createdLabel = getCreatedLabel(workflowCount, contents);

            toast(projectName ? `Project "${projectName}" ${createdLabel}.` : `Project ${createdLabel}.`);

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
        importPending: importProjectTemplateMutation.isPending || importProjectTemplateMutation.isSuccess,
        importProjectTemplate,
        importRefusal,
    };
};
