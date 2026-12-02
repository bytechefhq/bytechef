import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {ButtonGroup} from '@/components/ui/button-group';
import AgentsFilterLeftSidebarNav, {
    getAgentsFilter,
} from '@/pages/automation/agents/components/AgentsFilterLeftSidebarNav';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import isScheduledAgent from '@/pages/automation/agents/utils/isScheduledAgent';
import {PROJECTS_DOCUMENTATION_URL, getAutomationJourneySteps} from '@/pages/automation/journey/automationJourneySteps';
import {getAutomationJourney} from '@/pages/automation/journey/getAutomationJourney';
import loadProject from '@/pages/automation/project/loadProject';
import handleImportProject from '@/pages/automation/project/utils/handleImportProject';
import ProjectsFilterTitle from '@/pages/automation/projects/components/ProjectsFilterTitle';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ImportCodeWorkflowDialog from '@/pages/platform/code-workflow/components/ImportCodeWorkflowDialog';
import CopilotButton from '@/shared/components/copilot/CopilotButton';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import useButtonGroupDropdownAlign from '@/shared/hooks/useButtonGroupDropdownAlign';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import CategoryTagLeftSidebarNav from '@/shared/layout/CategoryTagLeftSidebarNav';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useImportProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectCategoriesQuery} from '@/shared/queries/automation/projectCategories.queries';
import {useGetProjectTagsQuery} from '@/shared/queries/automation/projectTags.queries';
import {ProjectWorkflowKeys} from '@/shared/queries/automation/projectWorkflows.queries';
import {ProjectKeys, useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useQueryClient} from '@tanstack/react-query';
import {
    ChevronDownIcon,
    CodeIcon,
    FileUpIcon,
    FilterXIcon,
    FolderIcon,
    LayoutTemplateIcon,
    PlusIcon,
    UploadIcon,
} from 'lucide-react';
import {useEffect, useMemo, useRef, useState} from 'react';
import {useNavigate, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

import NewCodeWorkflowDialog from './components/NewCodeWorkflowDialog';
import ProjectDialog from './components/ProjectDialog';
import ProjectList from './components/project-list/ProjectList';

export enum Type {
    Category,
    Tag,
}

// A workspace without projects is always at the first step.
const FIRST_RUN_JOURNEY = getAutomationJourney([], []);

const Projects = () => {
    const [newlyCreatedProjectId, setNewlyCreatedProjectId] = useState<number | undefined>();
    const [showImportCodeWorkflowDialog, setShowImportCodeWorkflowDialog] = useState(false);
    const [showNewCodeWorkflowDialog, setShowNewCodeWorkflowDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const isEnterpriseEdition = useApplicationInfoStore((state) => state.application?.edition === EditionType.EE);
    const workflowTemplatesEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);

    const canCreateProject = useHasWorkspaceScope(currentWorkspaceId, 'PROJECT_CREATE');

    const [searchParams] = useSearchParams();
    const fileInputRef = useRef<HTMLInputElement>(null);
    const navigate = useNavigate();
    const {captureEmptyStateAction, captureProjectImported} = useAnalytics();

    const {alignOffset, buttonGroupRef, dropdownMenuTriggerRef, handleOpenChange} = useButtonGroupDropdownAlign();

    const queryClient = useQueryClient();
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const importProjectMutation = useImportProjectMutation({
        onSuccess: () => {
            captureProjectImported();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            toast('Project is imported.');
        },
    });

    const ff_1039 = useFeatureFlagsStore()('ff-1039');

    const categoryId = searchParams.get('categoryId');
    const tagId = searchParams.get('tagId');

    const currentCategoryId = categoryId ? Number.parseInt(categoryId) : undefined;
    const currentTagId = tagId ? Number.parseInt(tagId) : undefined;

    const filterData = {
        id: currentCategoryId ?? currentTagId,
        type: tagId ? Type.Tag : Type.Category,
    };

    const agentsFilter = getAgentsFilter(searchParams);

    const isFiltered = filterData.id !== undefined || agentsFilter !== undefined;

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {
        data: categories,
        error: categoriesError,
        isLoading: categoriesIsLoading,
    } = useGetProjectCategoriesQuery(currentWorkspaceId!);

    const {
        data: projectGitConfigurations,
        error: projectGitConfigurationsError,
        isLoading: projectGitConfigurationsIsLoading,
    } = getProjectGitApi().useWorkspaceProjectGitConfigurationsQuery(currentWorkspaceId!, ff_1039);

    const {
        data: projects,
        error: projectsError,
        isLoading: projectsIsLoading,
    } = useGetWorkspaceProjectsQuery({
        categoryId: currentCategoryId,
        id: currentWorkspaceId!,
        tagId: currentTagId,
    });

    const isRefetchingProjects =
        queryClient.isFetching({
            exact: true,
            queryKey: ProjectKeys.filteredProjects({
                categoryId: currentCategoryId,
                id: currentWorkspaceId!,
                tagId: currentTagId,
            }),
        }) > 0;

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetProjectTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const initialLoadComplete = useInitialLoadComplete(projectsIsLoading);

    const isFirstRun = !isFiltered && projects?.length === 0;

    const {agents, agentsError, agentsIsLoading} = useAgents();

    const filteredProjects = useMemo(() => {
        if (!projects || !agentsFilter) {
            return projects;
        }

        const matchingAgents =
            agentsFilter === 'scheduled' ? agents.filter((agent) => isScheduledAgent(agent)) : agents;

        const agentProjectIds = new Set(matchingAgents.map((agent) => +agent.projectId));

        return projects.filter((project) => agentProjectIds.has(project.id!));
    }, [agents, agentsFilter, projects]);

    useEffect(() => {
        void loadProject();
    }, []);

    useEffect(() => {
        return registerPostTurn(Source.PROJECT, () => {
            queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            queryClient.invalidateQueries({queryKey: ProjectWorkflowKeys.workflows});
        });
    }, [queryClient, registerPostTurn]);

    return (
        <LayoutContainer
            header={
                isFirstRun ? (
                    <Header centerTitle position="main" title="Projects" />
                ) : (
                    projects &&
                    (projects.length > 0 || isFiltered) && (
                        <Header
                            centerTitle={true}
                            position="main"
                            right={
                                <div className="flex items-center gap-1">
                                    <CopilotButton source={Source.PROJECT} />

                                    {canCreateProject && (
                                        <ButtonGroup>
                                            <ProjectDialog
                                                onSuccess={(projectId) =>
                                                    projectId && setNewlyCreatedProjectId(projectId)
                                                }
                                                project={undefined}
                                                triggerNode={
                                                    <Button
                                                        aria-label="Create Project"
                                                        onSelect={(event) => event.preventDefault()}
                                                    >
                                                        New Project
                                                    </Button>
                                                }
                                            />

                                            <DropdownMenu>
                                                <DropdownMenuTrigger asChild>
                                                    <Button aria-label="More create options">
                                                        <ChevronDownIcon />
                                                    </Button>
                                                </DropdownMenuTrigger>

                                                <DropdownMenuContent align="end">
                                                    <ProjectDialog
                                                        onSuccess={(projectId) =>
                                                            projectId && setNewlyCreatedProjectId(projectId)
                                                        }
                                                        project={undefined}
                                                        triggerNode={
                                                            <DropdownMenuItem
                                                                icon={<PlusIcon />}
                                                                label="New Project"
                                                                onSelect={(event) => event.preventDefault()}
                                                            />
                                                        }
                                                    />

                                                    {workflowTemplatesEnabled && (
                                                        <DropdownMenuItem
                                                            icon={<LayoutTemplateIcon />}
                                                            label="From Template"
                                                            onClick={() => navigate(`templates`)}
                                                        />
                                                    )}

                                                    <DropdownMenuItem
                                                        icon={<UploadIcon />}
                                                        label="Import Project"
                                                        onClick={() => fileInputRef.current?.click()}
                                                    />

                                                    {isEnterpriseEdition && (
                                                        <>
                                                            <DropdownMenuItem
                                                                icon={<CodeIcon />}
                                                                label="New Code Project"
                                                                onClick={() => setShowNewCodeWorkflowDialog(true)}
                                                            />

                                                            <DropdownMenuItem
                                                                icon={<FileUpIcon />}
                                                                label="Import Code Project"
                                                                onClick={() => setShowImportCodeWorkflowDialog(true)}
                                                            />
                                                        </>
                                                    )}
                                                </DropdownMenuContent>
                                            </DropdownMenu>
                                        </ButtonGroup>
                                    )}
                                </div>
                            }
                            title={
                                <ProjectsFilterTitle
                                    agentsFilter={agentsFilter}
                                    categories={categories}
                                    filterByTag={filterData.type === Type.Tag}
                                    filterId={filterData.id}
                                    tags={tags}
                                />
                            }
                        />
                    )
                )
            }
            leftSidebarBody={
                <CategoryTagLeftSidebarNav
                    categories={categories}
                    categoriesIsLoading={categoriesIsLoading}
                    currentCategoryId={currentCategoryId}
                    currentTagId={currentTagId}
                    middleGroups={<AgentsFilterLeftSidebarNav currentAgentsFilter={agentsFilter} />}
                    otherFilterActive={agentsFilter !== undefined}
                    preservedSearchParams={agentsFilter ? `agents=${agentsFilter}` : undefined}
                    tags={tags}
                    tagsClassName="mb-0"
                    tagsEmptyMessage="No defined tags."
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="Projects" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader
                errors={[
                    categoriesError,
                    projectGitConfigurationsError,
                    projectsError,
                    tagsError,
                    agentsFilter ? agentsError : null,
                ]}
                loading={
                    categoriesIsLoading ||
                    projectGitConfigurationsIsLoading ||
                    projectsIsLoading ||
                    tagsIsLoading ||
                    (!!agentsFilter && agentsIsLoading)
                }
            >
                {filteredProjects && filteredProjects.length > 0 && tags ? (
                    <ProjectList
                        componentDefinitions={componentDefinitions}
                        defaultActiveTab={agentsFilter ? 'agents' : 'workflows'}
                        isRefetchingProjects={isRefetchingProjects}
                        newlyCreatedProjectId={newlyCreatedProjectId}
                        projectGitConfigurations={projectGitConfigurations ?? []}
                        projects={filteredProjects}
                        tags={tags}
                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                    />
                ) : isFiltered ? (
                    <EmptyState
                        description="Try a different filter."
                        icon={<FilterXIcon />}
                        title="No matching projects"
                    />
                ) : (
                    <EmptyState
                        actions={
                            canCreateProject && (
                                <ButtonGroup className="mx-auto" ref={buttonGroupRef}>
                                    <ProjectDialog
                                        onSuccess={(projectId) => projectId && setNewlyCreatedProjectId(projectId)}
                                        project={undefined}
                                        triggerNode={
                                            <Button
                                                aria-label="Create Project"
                                                label="Create Project"
                                                onClick={() =>
                                                    captureEmptyStateAction(
                                                        'projects',
                                                        'create_project',
                                                        FIRST_RUN_JOURNEY.stage
                                                    )
                                                }
                                            />
                                        }
                                    />

                                    <DropdownMenu onOpenChange={handleOpenChange}>
                                        <DropdownMenuTrigger asChild>
                                            <Button aria-label="More create options" ref={dropdownMenuTriggerRef}>
                                                <ChevronDownIcon />
                                            </Button>
                                        </DropdownMenuTrigger>

                                        <DropdownMenuContent align="start" alignOffset={alignOffset}>
                                            <ProjectDialog
                                                onSuccess={(projectId) =>
                                                    projectId && setNewlyCreatedProjectId(projectId)
                                                }
                                                project={undefined}
                                                triggerNode={
                                                    <DropdownMenuItem
                                                        icon={<PlusIcon />}
                                                        label="New Project"
                                                        onSelect={(event) => event.preventDefault()}
                                                    />
                                                }
                                            />

                                            {workflowTemplatesEnabled && (
                                                <DropdownMenuItem
                                                    icon={<LayoutTemplateIcon />}
                                                    label="From Template"
                                                    onClick={() => navigate(`templates`)}
                                                />
                                            )}

                                            <DropdownMenuItem
                                                icon={<UploadIcon />}
                                                label="Import Project"
                                                onClick={() => fileInputRef.current?.click()}
                                            />

                                            {isEnterpriseEdition && (
                                                <>
                                                    <DropdownMenuItem
                                                        icon={<CodeIcon />}
                                                        label="New Code Project"
                                                        onClick={() => setShowNewCodeWorkflowDialog(true)}
                                                    />

                                                    <DropdownMenuItem
                                                        icon={<FileUpIcon />}
                                                        label="Import Code Project"
                                                        onClick={() => setShowImportCodeWorkflowDialog(true)}
                                                    />
                                                </>
                                            )}
                                        </DropdownMenuContent>
                                    </DropdownMenu>
                                </ButtonGroup>
                            )
                        }
                        description="A project groups related workflows. Build and test a workflow inside it, then publish and deploy it so it runs on its own."
                        docsLink={{href: PROJECTS_DOCUMENTATION_URL, label: 'How projects work'}}
                        icon={<FolderIcon />}
                        title="Create your first project"
                    >
                        <JourneySteps
                            aria-label="Getting started"
                            steps={getAutomationJourneySteps(FIRST_RUN_JOURNEY.stepStatuses)}
                        />
                    </EmptyState>
                )}
            </PageLoader>

            <input
                accept=".zip"
                onChange={(event) => handleImportProject(event, currentWorkspaceId!, importProjectMutation)}
                ref={fileInputRef}
                style={{display: 'none'}}
                type="file"
            />

            {showImportCodeWorkflowDialog && (
                <ImportCodeWorkflowDialog
                    deployUrl="/api/automation/internal/projects/deploy"
                    description="Upload a built code project. If a project with the same name exists, it is redeployed."
                    fileFieldName="projectFile"
                    formFields={{workspaceId: String(currentWorkspaceId)}}
                    onClose={() => setShowImportCodeWorkflowDialog(false)}
                    onImported={() => queryClient.invalidateQueries({queryKey: ProjectKeys.projects})}
                    title="Import Code Project"
                />
            )}

            {showNewCodeWorkflowDialog && <NewCodeWorkflowDialog onClose={() => setShowNewCodeWorkflowDialog(false)} />}
        </LayoutContainer>
    );
};

export default Projects;
