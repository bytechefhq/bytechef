import Button from '@/components/Button/Button';
import {ComboBoxItemType} from '@/components/ComboBox';
import {Skeleton} from '@/components/ui/skeleton';
import ProjectDialog from '@/pages/automation/projects/components/ProjectDialog';
import ComponentRow from '@/pages/automation/template/components/ComponentRow';
import OrganizationTemplateNotFound from '@/pages/automation/template/components/OrganizationTemplateNotFound';
import TemplateLayoutContainer from '@/pages/automation/template/components/TemplateLayoutContainer';
import TemplateLoadError from '@/pages/automation/template/components/TemplateLoadError';
import WorkflowTemplatePreview from '@/pages/automation/template/components/WorkflowTemplatePreview';
import {useTemplateImportRefusal} from '@/pages/automation/template/hooks/useTemplateImportRefusal';
import {toPreviewWorkflow} from '@/pages/automation/template/utils/toPreviewWorkflow';
import ProjectsComboBox from '@/pages/automation/template/workflow-template/components/ProjectsComboBox';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {TemplateSource, useImportWorkflowTemplateMutation, useWorkflowTemplateQuery} from '@/shared/middleware/graphql';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {isOrganizationTemplateNotFoundError} from '@/shared/util/organizationTemplateErrors';
import {Loader2Icon, PlusIcon} from 'lucide-react';
import {useMemo, useState} from 'react';
import {useLocation, useNavigate, useParams} from 'react-router-dom';

const MAX_LOAD_RETRIES = 3;

interface WorkflowTemplateProps {
    fromInternalFlow?: boolean;
    source: TemplateSource;
}

const WorkflowTemplate = ({fromInternalFlow, source}: WorkflowTemplateProps) => {
    const {id, projectId, uuid} = useParams();

    const [connectedComponents, setConnectedComponents] = useState<string[]>([]);
    const [selectedProjectId, setSelectedProjectId] = useState<string | undefined>(projectId);

    const {state: locationState} = useLocation();
    const navigate = useNavigate();
    const {captureProjectWorkflowCreatedFromTemplate} = useAnalytics();
    const importRefusal = useTemplateImportRefusal({workflowCount: 1});

    const organizationSource = source === TemplateSource.Organization;

    const templateId = organizationSource ? uuid! : id!;

    const {
        data: {workflowTemplate} = {},
        error,
        isError,
        isFetching,
        isLoading,
        refetch,
    } = useWorkflowTemplateQuery(
        {
            id: templateId,
            source,
        },
        {
            retry: (failureCount, error) =>
                failureCount < MAX_LOAD_RETRIES && !(organizationSource && isOrganizationTemplateNotFoundError(error)),
        }
    );

    const {data: project} = useGetProjectQuery(projectId ? +projectId : 0, undefined, !!projectId);

    const importWorkflowTemplateMutation = useImportWorkflowTemplateMutation({
        onSuccess: ({importWorkflowTemplate}) => {
            captureProjectWorkflowCreatedFromTemplate();

            void navigate(`/automation/projects/${selectedProjectId}/project-workflows/${importWorkflowTemplate}`);
        },
    });

    const importPending = importWorkflowTemplateMutation.isPending || importWorkflowTemplateMutation.isSuccess;

    const handleClick = () => {
        if (selectedProjectId) {
            importWorkflowTemplateMutation.mutate({
                projectId: selectedProjectId,
                source,
                workflowUuid: templateId,
            });
        }
    };

    const handleOnChange = (item?: ComboBoxItemType) => {
        setSelectedProjectId(item?.value);
    };

    const handleProjectCreated = (projectId: number | void) => {
        if (projectId) {
            setSelectedProjectId(String(projectId));
        }
    };

    const previewWorkflow = useMemo<Workflow | undefined>(
        () => (workflowTemplate?.workflow ? toPreviewWorkflow(workflowTemplate.workflow) : undefined),
        [workflowTemplate?.workflow]
    );

    const backLabel = projectId ? 'Back to workflow templates' : 'Back to Projects';

    const backTo = projectId
        ? {
              pathname: `/automation/projects/${projectId}/templates`,
              search: locationState?.templatesSearch ?? '',
          }
        : '/automation/projects';

    if (isLoading) {
        return <WorkflowTemplateSkeleton fromInternalFlow={fromInternalFlow} />;
    }

    if (organizationSource && isOrganizationTemplateNotFoundError(error)) {
        return <OrganizationTemplateNotFound backLabel={backLabel} backTo={backTo} />;
    }

    if (!workflowTemplate) {
        return (
            <TemplateLoadError
                backLabel={backLabel}
                backTo={backTo}
                error={error}
                isError={isError}
                isFetching={isFetching}
                onRetry={() => void refetch()}
            />
        );
    }

    return (
        <TemplateLayoutContainer fromInternalFlow={fromInternalFlow}>
            <div className="flex w-7/12 flex-col space-y-5 p-5">
                <div>
                    <h1 className="mb-1 text-xl font-semibold text-primary">{workflowTemplate.workflow?.label}</h1>

                    <p className="text-sm leading-relaxed text-muted-foreground">
                        {workflowTemplate.description || 'No description available.'}
                    </p>
                </div>

                {projectId ? (
                    <div className="flex flex-col space-y-2">
                        <div>
                            Project: <span className="font-medium text-primary">{project?.name}</span>
                        </div>
                    </div>
                ) : (
                    <div className="flex flex-col space-y-2">
                        <div>Choose Project:</div>

                        <div className="flex items-center gap-2">
                            <div className="flex-1">
                                <ProjectsComboBox
                                    onChange={handleOnChange}
                                    value={selectedProjectId ? +selectedProjectId : undefined}
                                />
                            </div>

                            <ProjectDialog
                                onSuccess={handleProjectCreated}
                                project={undefined}
                                triggerNode={
                                    <Button
                                        aria-label="Create Project"
                                        icon={<PlusIcon />}
                                        size="icon"
                                        title="Create project"
                                        variant="outline"
                                    />
                                }
                            />
                        </div>
                    </div>
                )}

                <div className="relative flex-1 space-y-4">
                    <span>This template contains the following components:</span>

                    <div className="absolute top-5 bottom-0 w-full space-y-3 overflow-y-auto">
                        {workflowTemplate.components?.map((componentDefinition) => (
                            <ComponentRow
                                componentDefinition={componentDefinition!}
                                connectedComponents={connectedComponents}
                                key={componentDefinition!.name}
                                setConnectedComponents={setConnectedComponents}
                            />
                        ))}
                    </div>
                </div>

                <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
                    <Button
                        disabled={!selectedProjectId || importPending || !!importRefusal}
                        icon={importPending ? <Loader2Icon className="animate-spin" /> : undefined}
                        label={importPending ? 'Importing…' : 'Import now'}
                        onClick={handleClick}
                    />

                    {importRefusal && <p className="text-sm text-muted-foreground">{importRefusal}</p>}
                </div>
            </div>

            <div className="flex w-5/12 flex-col bg-muted">
                {previewWorkflow && <WorkflowTemplatePreview workflow={previewWorkflow} />}
            </div>
        </TemplateLayoutContainer>
    );
};

const WorkflowTemplateSkeleton = ({fromInternalFlow}: {fromInternalFlow?: boolean}) => (
    <TemplateLayoutContainer fromInternalFlow={fromInternalFlow}>
        <div aria-busy="true" className="flex w-7/12 flex-col space-y-5 p-5" role="status">
            <span className="sr-only">Loading template</span>

            <Skeleton className="h-6 w-1/2" />

            <Skeleton className="h-10 w-full" />

            <Skeleton className="h-20 w-full" />

            <Skeleton className="h-20 w-full" />
        </div>

        <div className="flex w-5/12 flex-col items-center gap-6 bg-muted p-10">
            <Skeleton className="h-14 w-48" />

            <Skeleton className="h-14 w-48" />
        </div>
    </TemplateLayoutContainer>
);

export default WorkflowTemplate;
