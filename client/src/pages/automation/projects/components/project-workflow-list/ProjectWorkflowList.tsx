import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EmptyList from '@/components/EmptyList';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ButtonGroup} from '@/components/ui/button-group';
import {useConvertN8nToWorkflow} from '@/pages/automation/project/hooks/useConverterN8nToWorkflow';
import handleImportN8nWorkflow from '@/pages/automation/project/utils/handleImportN8nWorkflow';
import handleImportWorkflow from '@/pages/automation/project/utils/handleImportWorkflow';
import ProjectWorkflowListItem from '@/pages/automation/projects/components/project-workflow-list/ProjectWorkflowListItem';
import WorkflowListSkeleton from '@/shared/components/WorkflowListSkeleton';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import useButtonGroupDropdownAlign from '@/shared/hooks/useButtonGroupDropdownAlign';
import {useHasEnabledAiProvider} from '@/shared/hooks/useHasEnabledAiProvider';
import {Project, Workflow} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useCreateProjectWorkflowMutation} from '@/shared/mutations/automation/workflows.mutations';
import {useGetProjectWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, LayoutTemplateIcon, LoaderCircleIcon, UploadIcon, WorkflowIcon} from 'lucide-react';
import {useRef, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

const ProjectWorkflowList = ({
    componentDefinitions,
    onWorkflowOpen,
    project,
    queryEnabled,
    taskDispatcherDefinitions,
}: {
    componentDefinitions?: ComponentDefinitionBasic[];
    onWorkflowOpen?: (workflow: Workflow) => void;
    project: Project;
    queryEnabled?: boolean;
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}) => {
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const {captureProjectWorkflowCreated, captureProjectWorkflowImported} = useAnalytics();
    const {alignOffset, buttonGroupRef, dropdownMenuTriggerRef, handleOpenChange} = useButtonGroupDropdownAlign();
    const navigate = useNavigate();

    const hiddenFileInputRef = useRef<HTMLInputElement>(null);
    const converterHiddenFileInputRef = useRef<HTMLInputElement>(null);

    const workflowTemplatesEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);

    const workflowComponentDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    } = {};

    const {data: workflows, isLoading: isProjectWorkflowsLoading} = useGetProjectWorkflowsQuery(
        project.id!,
        queryEnabled && !!project.id
    );

    const workflowTaskDispatcherDefinitions: {
        [key: string]: ComponentDefinitionBasic | undefined;
    } = {};

    const queryClient = useQueryClient();

    const {convertN8nWorkflow} = useConvertN8nToWorkflow();
    const {hasEnabledAiProvider, isPending: isAiProviderCheckPending} = useHasEnabledAiProvider();

    const importN8nWorkflowDisabled = !isAiProviderCheckPending && !hasEnabledAiProvider;
    const [isImportingN8nWorkflow, setIsImportingN8nWorkflow] = useState(false);

    const createProjectWorkflowMutation = useCreateProjectWorkflowMutation({
        onSuccess: (response) => {
            captureProjectWorkflowCreated();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            void navigate(`/automation/projects/${project.id}/project-workflows/${response.projectWorkflowId}`);
        },
    });

    const importProjectWorkflowMutation = useCreateProjectWorkflowMutation({
        onSuccess: () => {
            captureProjectWorkflowImported();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.project(project.id!)});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            if (hiddenFileInputRef.current) {
                hiddenFileInputRef.current.value = '';
            }

            toast('Workflow is imported.');
        },
    });

    return !componentDefinitions || !taskDispatcherDefinitions || isProjectWorkflowsLoading ? (
        <WorkflowListSkeleton
            label={`Loading workflows of ${project.name}`}
            modifiedDateUnderName
            workflowCount={project.projectWorkflowIds?.length}
        />
    ) : (
        <div>
            {workflows && workflows.length > 0 ? (
                <>
                    <ul className="divide-y divide-stroke-neutral-primary">
                        {workflows
                            .sort((a, b) => a.label!.localeCompare(b.label!))
                            .map((workflow) => {
                                const componentNames = [
                                    ...(workflow.workflowTriggerComponentNames ?? []),
                                    ...(workflow.workflowTaskComponentNames ?? []),
                                ];

                                componentNames?.map((componentName) => {
                                    if (!workflowComponentDefinitions[componentName]) {
                                        workflowComponentDefinitions[componentName] = componentDefinitions?.find(
                                            (componentDefinition) => componentDefinition.name === componentName
                                        );
                                    }

                                    if (!workflowTaskDispatcherDefinitions[componentName]) {
                                        workflowTaskDispatcherDefinitions[componentName] =
                                            taskDispatcherDefinitions?.find(
                                                (taskDispatcherDefinition) =>
                                                    taskDispatcherDefinition.name === componentName
                                            );
                                    }
                                });

                                const filteredComponentNames = componentNames?.filter(
                                    (item, index) => componentNames?.indexOf(item) === index
                                );

                                return (
                                    <ProjectWorkflowListItem
                                        filteredComponentNames={filteredComponentNames}
                                        key={workflow.id}
                                        onWorkflowOpen={onWorkflowOpen}
                                        project={project}
                                        workflow={workflow}
                                        workflowComponentDefinitions={workflowComponentDefinitions}
                                        workflowTaskDispatcherDefinitions={workflowTaskDispatcherDefinitions}
                                    />
                                );
                            })}
                    </ul>
                </>
            ) : (
                <div className="flex justify-center py-8">
                    <EmptyList
                        button={
                            project.codeWorkflow ? undefined : (
                                <WorkflowDialog
                                    createWorkflowMutation={createProjectWorkflowMutation}
                                    parentId={project.id}
                                    triggerNode={
                                        <ButtonGroup className="mx-auto" ref={buttonGroupRef}>
                                            <Button
                                                onClick={(event) => {
                                                    event.stopPropagation();

                                                    setShowWorkflowDialog(true);
                                                }}
                                            >
                                                Create Workflow
                                            </Button>

                                            <DropdownMenu onOpenChange={handleOpenChange}>
                                                <DropdownMenuTrigger asChild>
                                                    <Button
                                                        aria-label="More Workflow Creation Actions"
                                                        icon={
                                                            isImportingN8nWorkflow ? (
                                                                <LoaderCircleIcon className="animate-spin" />
                                                            ) : (
                                                                <ChevronDownIcon />
                                                            )
                                                        }
                                                        ref={dropdownMenuTriggerRef}
                                                    ></Button>
                                                </DropdownMenuTrigger>

                                                <DropdownMenuContent align="start" alignOffset={alignOffset}>
                                                    {workflowTemplatesEnabled && (
                                                        <DropdownMenuItem
                                                            icon={<LayoutTemplateIcon />}
                                                            label="From Template"
                                                            onClick={(event) => {
                                                                event.stopPropagation();

                                                                void navigate(`./${project.id}/templates`);
                                                            }}
                                                        />
                                                    )}

                                                    <DropdownMenuItem
                                                        icon={<UploadIcon />}
                                                        label="Import Workflow"
                                                        onClick={(event) => {
                                                            event.stopPropagation();

                                                            if (hiddenFileInputRef.current) {
                                                                hiddenFileInputRef.current.click();
                                                            }
                                                        }}
                                                    />

                                                    <Tooltip>
                                                        <TooltipTrigger asChild>
                                                            <span className="block">
                                                                <DropdownMenuItem
                                                                    disabled={importN8nWorkflowDisabled}
                                                                    icon={<UploadIcon />}
                                                                    label="Import n8n Workflow"
                                                                    onClick={(event) => {
                                                                        event.stopPropagation();

                                                                        if (converterHiddenFileInputRef.current) {
                                                                            converterHiddenFileInputRef.current.click();
                                                                        }
                                                                    }}
                                                                />
                                                            </span>
                                                        </TooltipTrigger>

                                                        {importN8nWorkflowDisabled && (
                                                            <TooltipContent>
                                                                Enable an AI provider to import n8n workflows.
                                                            </TooltipContent>
                                                        )}
                                                    </Tooltip>
                                                </DropdownMenuContent>
                                            </DropdownMenu>
                                        </ButtonGroup>
                                    }
                                    useGetWorkflowQuery={useGetWorkflowQuery}
                                />
                            )
                        }
                        icon={<WorkflowIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message={
                            project.codeWorkflow
                                ? 'Add a workflow to the project source.'
                                : 'Get started by creating a new workflow.'
                        }
                        title="No Workflows"
                    />
                </div>
            )}

            {showWorkflowDialog && (
                <WorkflowDialog
                    createWorkflowMutation={createProjectWorkflowMutation}
                    onClose={() => setShowWorkflowDialog(false)}
                    parentId={project.id}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                />
            )}

            <input
                accept=".json,.yaml,.yml"
                alt="file"
                className="hidden"
                onChange={(event) => handleImportWorkflow(event, project.id!, importProjectWorkflowMutation)}
                ref={hiddenFileInputRef}
                type="file"
            />

            <input
                accept=".json"
                className="hidden"
                onChange={async (event) => {
                    if (!event.target.files?.length) {
                        return;
                    }

                    try {
                        setIsImportingN8nWorkflow(true);
                        await handleImportN8nWorkflow(
                            event,
                            project.id!,
                            importProjectWorkflowMutation,
                            convertN8nWorkflow
                        );
                    } finally {
                        setIsImportingN8nWorkflow(false);

                        if (converterHiddenFileInputRef.current) {
                            converterHiddenFileInputRef.current.value = '';
                        }
                    }
                }}
                ref={converterHiddenFileInputRef}
                type="file"
            />
        </div>
    );
};

export default ProjectWorkflowList;
