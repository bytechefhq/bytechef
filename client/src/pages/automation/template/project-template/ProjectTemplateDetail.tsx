import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import OrganizationTemplateNotFound from '@/pages/automation/template/components/OrganizationTemplateNotFound';
import WorkflowTemplatePreview from '@/pages/automation/template/components/WorkflowTemplatePreview';
import ProjectTemplateBeforeImport, {
    RequiredConnectionI,
} from '@/pages/automation/template/project-template/components/ProjectTemplateBeforeImport';
import ProjectTemplateDetailHeader from '@/pages/automation/template/project-template/components/ProjectTemplateDetailHeader';
import ProjectTemplateWorkflowList, {
    TemplateWorkflowItemI,
    getWorkflowTabId,
} from '@/pages/automation/template/project-template/components/ProjectTemplateWorkflowList';
import {useProjectTemplateImport} from '@/pages/automation/template/project-template/hooks/useProjectTemplateImport';
import {isCodeWorkflowTemplate} from '@/pages/automation/template/utils/isCodeWorkflowTemplate';
import {toPreviewWorkflow} from '@/pages/automation/template/utils/toPreviewWorkflow';
import {TemplateSource, useProjectTemplateQuery} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {isOrganizationTemplateNotFoundError} from '@/shared/util/organizationTemplateErrors';
import {CircleAlertIcon, LayoutTemplateIcon, Loader2Icon, RefreshCwIcon} from 'lucide-react';
import {useId, useMemo, useState} from 'react';
import {Link, useLocation, useParams} from 'react-router-dom';

const TEMPLATES_PATH = '/automation/projects/templates';

const DATA_SYNCS_DIRECTORY = 'data-syncs';

const CONTENT_LABELS = new Map<string, {plural: string; singular: string}>([
    ['agents', {plural: 'agents', singular: 'agent'}],
    [DATA_SYNCS_DIRECTORY, {plural: 'data syncs', singular: 'data sync'}],
]);

const MANUAL_TRIGGER_NAME = 'manual';

const MAX_LOAD_RETRIES = 1;

const getContentLabel = (count: number, directory: string) => {
    const contentLabel = CONTENT_LABELS.get(directory);

    if (!contentLabel) {
        return `${count} ${directory.replaceAll('-', ' ')}`;
    }

    return `${count} ${count === 1 ? contentLabel.singular : contentLabel.plural}`;
};

interface ProjectTemplateDetailProps {
    source: TemplateSource;
}

const ProjectTemplateDetail = ({source}: ProjectTemplateDetailProps) => {
    const [selectedWorkflowId, setSelectedWorkflowId] = useState<string | undefined>();

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const environments = useEnvironmentStore((state) => state.environments);

    const {id, uuid} = useParams();
    const {state: locationState} = useLocation();
    const workflowsHeadingId = useId();
    const previewPanelId = useId();

    const organizationSource = source === TemplateSource.Organization;

    const templateId = organizationSource ? uuid! : id!;

    const {
        data: {projectTemplate} = {},
        error,
        isError,
        isFetching,
        isLoading,
        refetch,
    } = useProjectTemplateQuery(
        {id: templateId, source},
        {
            retry: (failureCount, error) =>
                failureCount < MAX_LOAD_RETRIES && !(organizationSource && isOrganizationTemplateNotFoundError(error)),
        }
    );

    const projectName = projectTemplate?.project?.name;

    const {currentWorkspaceName, importPending, importProjectTemplate} = useProjectTemplateImport({
        projectName,
        source,
        templateId,
        workflowCount: projectTemplate?.workflows.length ?? 0,
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        clusterElementDefinitions: true,
        triggerDefinitions: true,
    });

    const {data: workspaceProjects} = useGetWorkspaceProjectsQuery({id: currentWorkspaceId!}, !!currentWorkspaceId);

    // Connection status only matters for a template whose components require one; most need none.
    const needsConnection = !!projectTemplate?.components.some((component) =>
        component.value.some((componentDefinition) => componentDefinition?.connection?.authorizationRequired)
    );

    const {data: workspaceConnections} = useGetWorkspaceConnectionsQuery(
        {environmentId: currentEnvironmentId, id: currentWorkspaceId!},
        !!currentWorkspaceId && needsConnection
    );

    // Set by the gallery's card link, so Back returns to the gallery with the filters the user left it with.
    const backTo = {pathname: TEMPLATES_PATH, search: locationState?.templatesSearch ?? ''};

    const workflows = useMemo<TemplateWorkflowItemI[]>(
        () =>
            (projectTemplate?.workflows ?? []).map((templateWorkflow) => {
                const triggerName = templateWorkflow.workflow.triggers[0]?.type.split('/')[0] ?? MANUAL_TRIGGER_NAME;

                const triggerDefinition = componentDefinitions?.find(
                    (componentDefinition) => componentDefinition.name === triggerName
                );

                const workflowComponents =
                    projectTemplate?.components.find((component) => component.key === templateWorkflow.id)?.value ?? [];

                return {
                    apps: workflowComponents
                        .filter((component) => component != null)
                        .map((component) => ({
                            icon: component!.icon,
                            name: component!.name,
                            title: component!.title || component!.name,
                        })),
                    description: templateWorkflow.description,
                    id: templateWorkflow.id,
                    label: templateWorkflow.label,
                    stepCount: templateWorkflow.workflow.tasks.length,
                    triggerIcon: triggerDefinition?.icon,
                    triggerTitle:
                        triggerDefinition?.title || (triggerName === MANUAL_TRIGGER_NAME ? 'Manual' : triggerName),
                };
            }),
        [componentDefinitions, projectTemplate]
    );

    // Only connections a component requires: an app with optional authentication (HTTP Client) runs without one.
    const requiredConnections = useMemo<RequiredConnectionI[]>(() => {
        const requiredConnectionsByComponentName = new Map<string, RequiredConnectionI>();

        projectTemplate?.components
            .flatMap((component) => component.value)
            .filter((component) => component?.connection?.authorizationRequired)
            .forEach((component) => {
                const componentName = component!.name;

                if (requiredConnectionsByComponentName.has(componentName)) {
                    return;
                }

                requiredConnectionsByComponentName.set(componentName, {
                    componentName,
                    connectionCount: workspaceConnections?.filter(
                        (connection) => connection.componentName === componentName
                    ).length,
                    icon: component!.icon,
                    title: component!.title || componentName,
                });
            });

        return [...requiredConnectionsByComponentName.values()];
    }, [projectTemplate, workspaceConnections]);

    const existingProjectCount = projectName
        ? (workspaceProjects?.filter((project) => project.name === projectName).length ?? 0)
        : 0;

    const environmentName = environments.find((environment) => environment.id === currentEnvironmentId)?.name;

    // Fall back to the first workflow when the selected one is no longer in the template (e.g. after a refetch).
    const previewedWorkflowId =
        workflows.find((workflow) => workflow.id === selectedWorkflowId)?.id ?? workflows[0]?.id;

    const previewedWorkflowItem = workflows.find((workflow) => workflow.id === previewedWorkflowId);

    const previewWorkflow = useMemo(() => {
        const templateWorkflow = projectTemplate?.workflows.find((workflow) => workflow.id === previewedWorkflowId);

        return templateWorkflow ? toPreviewWorkflow(templateWorkflow.workflow) : undefined;
    }, [previewedWorkflowId, projectTemplate]);

    if (isLoading) {
        return <ProjectTemplateDetailSkeleton />;
    }

    if (organizationSource && isOrganizationTemplateNotFoundError(error)) {
        return <OrganizationTemplateNotFound backLabel="Back to project templates" backTo={backTo} />;
    }

    // A failed background refetch keeps the template already shown; the error state is only for a page with nothing to show.
    if (!projectTemplate) {
        const errorMessage = error instanceof Error && error.message ? error.message.replace(/\.$/, '') : undefined;

        return (
            <div className="flex size-full items-center justify-center bg-surface-main p-6">
                <EmptyList
                    button={
                        <div className="flex flex-wrap items-center justify-center gap-3">
                            {isError && (
                                <Button
                                    disabled={isFetching}
                                    icon={isFetching ? <Loader2Icon className="animate-spin" /> : <RefreshCwIcon />}
                                    label={isFetching ? 'Trying again…' : 'Try again'}
                                    onClick={() => void refetch()}
                                    variant="outline"
                                />
                            )}

                            <Link className="text-sm text-content-brand-primary hover:underline" to={backTo}>
                                Back to project templates
                            </Link>
                        </div>
                    }
                    icon={
                        isError ? (
                            <CircleAlertIcon className="size-10 text-content-destructive-primary" />
                        ) : (
                            <LayoutTemplateIcon className="size-10 text-content-neutral-secondary" />
                        )
                    }
                    message={
                        isError
                            ? `${errorMessage ? `${errorMessage}. ` : ''}Check your connection and try again.`
                            : 'It may have been removed or renamed.'
                    }
                    title={isError ? "Couldn't load this template" : 'Template not found'}
                />
            </div>
        );
    }

    const {contents} = projectTemplate;

    const codeWorkflow = organizationSource && isCodeWorkflowTemplate(projectTemplate.workflows);

    return (
        <div className="flex size-full flex-col overflow-y-auto bg-surface-main md:overflow-hidden">
            <ProjectTemplateDetailHeader
                authorName={projectTemplate.authorName}
                backTo={backTo}
                importPending={importPending}
                onImport={importProjectTemplate}
                projectName={projectName}
                workflowCount={workflows.length}
                workspaceName={currentWorkspaceName}
            />

            <div className="flex flex-col md:min-h-0 md:flex-1 md:flex-row">
                <aside className="flex flex-col gap-6 border-b border-stroke-neutral-secondary bg-surface-neutral-primary p-4 md:w-[360px] md:shrink-0 md:overflow-y-auto md:border-r md:border-b-0 md:p-5">
                    {projectTemplate.description && (
                        <p className="max-w-prose text-sm text-content-neutral-secondary">
                            {projectTemplate.description}
                        </p>
                    )}

                    <ProjectTemplateBeforeImport
                        environmentName={environmentName}
                        existingProjectCount={existingProjectCount}
                        projectName={projectName}
                        requiredConnections={requiredConnections}
                    />

                    {organizationSource && (contents.length > 0 || codeWorkflow) && (
                        <div className="flex flex-col gap-1 text-sm text-content-neutral-secondary">
                            {contents.map(({count, directory}) => (
                                <p key={directory}>{`Also creates: ${getContentLabel(count, directory)}`}</p>
                            ))}

                            {contents.some(({directory}) => directory === DATA_SYNCS_DIRECTORY) && (
                                <p>
                                    Data syncs were taken when the template was published, not from the project&apos;s
                                    published version.
                                </p>
                            )}

                            {codeWorkflow && (
                                <p>
                                    This project is a code workflow: importing creates the project from its source only.
                                </p>
                            )}
                        </div>
                    )}

                    <section className="flex flex-col gap-2">
                        <h2
                            className="flex items-baseline gap-1.5 text-sm font-semibold text-content-neutral-primary"
                            id={workflowsHeadingId}
                        >
                            Workflows
                            <span className="font-normal text-content-neutral-secondary">{workflows.length}</span>
                        </h2>

                        <ProjectTemplateWorkflowList
                            labelledBy={workflowsHeadingId}
                            onSelect={setSelectedWorkflowId}
                            panelId={previewPanelId}
                            selectedWorkflowId={previewedWorkflowId}
                            workflows={workflows}
                        />
                    </section>
                </aside>

                <section
                    aria-labelledby={previewedWorkflowId ? getWorkflowTabId(previewedWorkflowId) : undefined}
                    className="flex min-w-0 flex-col md:min-h-0 md:flex-1"
                    id={previewPanelId}
                    role="tabpanel"
                >
                    {previewedWorkflowItem && (
                        <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-4 py-3 md:px-5">
                            <div className="flex min-w-0 flex-wrap items-baseline gap-x-2.5 gap-y-0.5">
                                <span className="text-sm font-semibold text-content-neutral-primary">
                                    {previewedWorkflowItem.label}
                                </span>

                                <span className="text-xs text-content-neutral-secondary">
                                    {`${previewedWorkflowItem.triggerTitle} trigger · ${previewedWorkflowItem.stepCount === 1 ? '1 step' : `${previewedWorkflowItem.stepCount} steps`}`}
                                </span>
                            </div>

                            <span className="text-xs text-content-neutral-secondary">Read-only preview</span>
                        </div>
                    )}

                    <div className="h-[420px] min-h-0 md:h-auto md:flex-1">
                        {previewWorkflow && previewedWorkflowId && (
                            <WorkflowTemplatePreview key={previewedWorkflowId} workflow={previewWorkflow} />
                        )}
                    </div>
                </section>
            </div>
        </div>
    );
};

const ProjectTemplateDetailSkeleton = () => (
    <div aria-busy="true" className="flex size-full flex-col bg-surface-main" role="status">
        <span className="sr-only">Loading template</span>

        <div className="flex items-center justify-between border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-4 py-3 md:px-6">
            <div className="flex flex-col gap-2">
                <Skeleton className="h-3 w-28" />

                <Skeleton className="h-5 w-48" />
            </div>

            <Skeleton className="h-9 w-28" />
        </div>

        <div className="flex min-h-0 flex-1 flex-col md:flex-row">
            <div className="flex flex-col gap-3 border-b border-stroke-neutral-secondary bg-surface-neutral-primary p-4 md:w-[360px] md:border-r md:border-b-0 md:p-5">
                <Skeleton className="h-16 w-full" />

                <Skeleton className="h-14 w-full" />

                <Skeleton className="h-20 w-full" />

                <Skeleton className="h-20 w-full" />
            </div>

            <div className="flex flex-1 flex-col items-center gap-6 p-10">
                <Skeleton className="h-14 w-64" />

                <Skeleton className="h-14 w-64" />
            </div>
        </div>
    </div>
);

export default ProjectTemplateDetail;
