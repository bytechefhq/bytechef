import Button from '@/components/Button/Button';
import ComponentRow from '@/pages/automation/template/components/ComponentRow';
import TemplateLayoutContainer from '@/pages/automation/template/components/TemplateLayoutContainer';
import TemplateLoadError from '@/pages/automation/template/components/TemplateLoadError';
import TemplateSkeleton from '@/pages/automation/template/components/TemplateSkeleton';
import WorkflowTemplatePreview from '@/pages/automation/template/components/WorkflowTemplatePreview';
import {useProjectTemplateImport} from '@/pages/automation/template/project-template/hooks/useProjectTemplateImport';
import {toPreviewWorkflow} from '@/pages/automation/template/utils/toPreviewWorkflow';
import {TemplateSource, useProjectTemplateQuery} from '@/shared/middleware/graphql';
import {Loader2Icon} from 'lucide-react';
import {useMemo, useState} from 'react';
import {useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

interface ProjectTemplateProps {
    source: TemplateSource;
}

const ProjectTemplate = ({source}: ProjectTemplateProps) => {
    const [connectedComponents, setConnectedComponents] = useState<string[]>([]);
    const [selectedWorkflowId, setSelectedWorkflowId] = useState<string | undefined>();

    const {id} = useParams();

    const {
        data: {projectTemplate} = {},
        error,
        isError,
        isFetching,
        isPending,
        refetch,
    } = useProjectTemplateQuery({
        id: id!,
        source,
    });

    const projectName = projectTemplate?.project?.name;

    const {currentWorkspaceName, importPending, importProjectTemplate, importRefusal} = useProjectTemplateImport({
        contents: projectTemplate?.contents,
        projectName,
        source,
        templateId: id!,
        workflowCount: projectTemplate?.workflows.length ?? 0,
    });

    const previewedTemplateWorkflow =
        projectTemplate?.workflows.find((workflow) => workflow.id === selectedWorkflowId) ??
        projectTemplate?.workflows[0];

    const previewWorkflow = useMemo(
        () => (previewedTemplateWorkflow ? toPreviewWorkflow(previewedTemplateWorkflow.workflow) : undefined),
        [previewedTemplateWorkflow]
    );

    if (isPending) {
        return <TemplateSkeleton />;
    }

    if (!projectTemplate) {
        return (
            <TemplateLoadError
                backLabel="Back to Projects"
                backTo="/automation/projects"
                error={error}
                isError={isError}
                isFetching={isFetching}
                onRetry={() => void refetch()}
            />
        );
    }

    return (
        <TemplateLayoutContainer>
            <div className="flex w-7/12 flex-col space-y-5 p-6">
                <div>
                    <h1 className="mb-1 text-xl font-semibold text-primary">{projectName}</h1>

                    <p className="max-w-prose text-sm leading-relaxed text-muted-foreground">
                        {projectTemplate.description || 'No description available.'}
                    </p>
                </div>

                <div className="relative flex-1 space-y-4">
                    <span>This template contains the following components:</span>

                    <div className="absolute top-5 bottom-0 w-full space-y-3 overflow-y-auto">
                        {projectTemplate.workflows.map((workflow) => {
                            const componentDefinitions = projectTemplate.components.find(
                                (component) => component!.key === workflow!.id
                            )!.value;

                            const previewed = workflow.id === previewedTemplateWorkflow?.id;

                            return (
                                <div className="flex-1 space-y-4" key={workflow?.id}>
                                    <h3>
                                        <button
                                            aria-pressed={previewed}
                                            className={twMerge(
                                                'flex w-full items-center justify-between gap-2 rounded-md px-2 py-1 text-left font-semibold hover:bg-surface-neutral-primary-hover focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                                                previewed && 'bg-surface-brand-secondary text-content-brand-primary'
                                            )}
                                            onClick={() => setSelectedWorkflowId(workflow.id)}
                                            type="button"
                                        >
                                            {workflow?.label}

                                            {previewed && (
                                                <span className="shrink-0 text-xs font-normal">In preview</span>
                                            )}
                                        </button>
                                    </h3>

                                    <div className="space-y-3">
                                        {componentDefinitions.map((componentDefinition) => (
                                            <ComponentRow
                                                componentDefinition={componentDefinition!}
                                                connectedComponents={connectedComponents}
                                                key={componentDefinition!.name}
                                                setConnectedComponents={setConnectedComponents}
                                            />
                                        ))}
                                    </div>
                                </div>
                            );
                        })}
                    </div>
                </div>

                <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
                    <Button
                        disabled={importPending || !!importRefusal}
                        icon={importPending ? <Loader2Icon className="animate-spin" /> : undefined}
                        label={importPending ? 'Importing…' : 'Import now'}
                        onClick={importProjectTemplate}
                    />

                    <p className="text-sm text-muted-foreground">
                        {importRefusal ||
                            (currentWorkspaceName ? (
                                <>
                                    Creates a new project in the{' '}
                                    <span className="font-medium text-foreground">{currentWorkspaceName}</span>{' '}
                                    workspace.
                                </>
                            ) : (
                                'Creates a new project in your current workspace.'
                            ))}
                    </p>
                </div>
            </div>

            <div className="flex w-5/12 flex-col bg-muted">
                {previewedTemplateWorkflow && previewWorkflow && (
                    <>
                        <p className="truncate border-b border-border px-4 py-2 text-sm">
                            <span className="text-muted-foreground">Preview: </span>

                            <span className="font-medium">{previewedTemplateWorkflow.label}</span>
                        </p>

                        <div className="min-h-0 flex-1">
                            <WorkflowTemplatePreview key={previewedTemplateWorkflow.id} workflow={previewWorkflow} />
                        </div>
                    </>
                )}
            </div>
        </TemplateLayoutContainer>
    );
};

export default ProjectTemplate;
