import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ButtonGroup} from '@/components/ui/button-group';
import {DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {ScrollArea} from '@/components/ui/scroll-area';
import {Skeleton} from '@/components/ui/skeleton';
import {Tabs, TabsList, TabsTrigger} from '@/components/ui/tabs';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import ProjectAppCreationActions from '@/pages/automation/apps/components/ProjectAppCreationActions';
import useWorkspaceApps from '@/pages/automation/apps/hooks/useWorkspaceApps';
import resetAppQueries from '@/pages/automation/apps/utils/resetAppQueries';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import ProjectAgentsList from '@/pages/automation/project/components/projects-sidebar/components/ProjectAgentsList';
import ProjectAppsList from '@/pages/automation/project/components/projects-sidebar/components/ProjectAppsList';
import ProjectDataSyncsList from '@/pages/automation/project/components/projects-sidebar/components/ProjectDataSyncsList';
import ProjectSelect from '@/pages/automation/project/components/projects-sidebar/components/ProjectSelect';
import ProjectWorkflowsList from '@/pages/automation/project/components/projects-sidebar/components/ProjectWorkflowsList';
import WorkflowsListItem from '@/pages/automation/project/components/projects-sidebar/components/WorkflowsListItem';
import WorkflowsListSkeleton from '@/pages/automation/project/components/projects-sidebar/components/WorkflowsListSkeleton';
import {useProjectsLeftSidebar} from '@/pages/automation/project/components/projects-sidebar/hooks/useProjectsLeftSidebar';
import {useCreateProjectWorkflow} from '@/pages/automation/project/hooks/useCreateProjectWorkflow';
import {useImportProjectWorkflow} from '@/pages/automation/project/hooks/useImportProjectWorkflow';
import handleImportProject from '@/pages/automation/project/utils/handleImportProject';
import ProjectDialog from '@/pages/automation/projects/components/ProjectDialog';
import ProjectAgentCreationActions from '@/pages/automation/projects/components/project-agent-list/ProjectAgentCreationActions';
import ProjectDataSyncCreationActions from '@/pages/automation/projects/components/project-data-sync-list/ProjectDataSyncCreationActions';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BetaBadge from '@/shared/components/BetaBadge';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import WorkflowsListFilter from '@/shared/components/workflow/WorkflowsListFilter';
import {CODE_WORKFLOW_SORT_OPTIONS, SORT_OPTIONS, SOURCE_ORDER_SORT_OPTION} from '@/shared/constants';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useCodeWorkflowSourceQuery} from '@/shared/middleware/graphql';
import {useImportProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {
    useGetProjectWorkflowsQuery,
    useGetWorkspaceWorkflowsQuery,
} from '@/shared/queries/automation/projectWorkflows.queries';
import {ProjectKeys, useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon, LayoutTemplateIcon, LoaderCircleIcon, PlusIcon, UploadIcon} from 'lucide-react';
import {RefObject, useEffect, useMemo, useRef, useState} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

type ProjectsLeftSidebarTabType = 'agents' | 'apps' | 'dataSyncs' | 'workflows';

const getInitialTab = (
    currentAgentId?: string,
    currentDataSyncId?: string,
    currentAppId?: string
): ProjectsLeftSidebarTabType => {
    if (currentAppId) {
        return 'apps';
    }

    if (currentDataSyncId) {
        return 'dataSyncs';
    }

    return currentAgentId ? 'agents' : 'workflows';
};

interface ProjectsLeftSidebarProps {
    bottomResizablePanelRef?: RefObject<PanelImperativeHandle | null>;
    currentAgentId?: string;
    currentAppId?: string;
    currentDataSyncId?: string;
    onProjectClick: (projectId: number, projectWorkflowId: number) => void;
    projectId: number;
    currentWorkflowId: string;
}

const ProjectsLeftSidebar = ({
    bottomResizablePanelRef,
    currentAgentId,
    currentAppId,
    currentDataSyncId,
    currentWorkflowId,
    onProjectClick,
    projectId,
}: ProjectsLeftSidebarProps) => {
    const [selectedProjectId, setSelectedProjectId] = useState(!isNaN(projectId) ? projectId : 0);
    const [sortBy, setSortBy] = useState<string>();
    const [searchValue, setSearchValue] = useState('');
    const [agentSearchValue, setAgentSearchValue] = useState('');
    const [agentSortBy, setAgentSortBy] = useState('last-edited');
    const [activeTab, setActiveTab] = useState<ProjectsLeftSidebarTabType>(
        getInitialTab(currentAgentId, currentDataSyncId, currentAppId)
    );
    const [isLoading, setIsLoading] = useState(false);
    const [showProjectDialog, setShowProjectDialog] = useState(false);
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const projectFileInputRef = useRef<HTMLInputElement>(null);
    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: eachProjectWorkflows, isLoading: projectWorkflowsLoading} = useGetProjectWorkflowsQuery(
        selectedProjectId,
        selectedProjectId !== 0
    );
    const {data: allProjectsWorkflows, isLoading: allProjectsWorkflowsLoading} = useGetWorkspaceWorkflowsQuery(
        currentWorkspaceId!,
        selectedProjectId === 0 && !!currentWorkspaceId
    );
    const workflows = eachProjectWorkflows || allProjectsWorkflows;

    const {calculateTimeDifference, getFilteredWorkflows, getWorkflowsProjectId} = useProjectsLeftSidebar();

    const workflowTemplatesEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);

    const {
        data: projects,
        isLoading: projectsLoading,
        refetch: refetchProjects,
    } = useGetWorkspaceProjectsQuery({
        id: currentWorkspaceId!,
    });

    const targetProjectId = selectedProjectId === 0 ? projectId : selectedProjectId;

    const createProjectWorkflowMutation = useCreateProjectWorkflow({
        bottomResizablePanelRef,
        projectId: targetProjectId,
    });

    const {
        handleN8nWorkflowFileChange,
        handleWorkflowFileChange,
        importN8nWorkflowDisabled,
        isImportingN8nWorkflow,
        n8nWorkflowFileInputRef,
        workflowFileInputRef,
    } = useImportProjectWorkflow(targetProjectId);

    const {captureProjectImported} = useAnalytics();
    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const importProjectMutation = useImportProjectMutation({
        onSuccess: () => {
            captureProjectImported();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            resetAppQueries(queryClient);

            toast('Project is imported.');
        },
    });

    const findProjectIdByWorkflow = getWorkflowsProjectId(projects || []);

    const selectedProject = projects?.find((project) => project.id === selectedProjectId);

    const targetProject = projects?.find((project) => project.id === targetProjectId);

    const codeWorkflowSortShown = selectedProjectId !== 0 && !!selectedProject?.codeWorkflow;

    const {data: codeWorkflowSourceData} = useCodeWorkflowSourceQuery(
        {projectId: selectedProjectId},
        {enabled: codeWorkflowSortShown}
    );

    const codeWorkflowSource = codeWorkflowSortShown ? (codeWorkflowSourceData?.codeWorkflowSource ?? '') : undefined;

    const effectiveSortBy = sortBy || (codeWorkflowSortShown ? SOURCE_ORDER_SORT_OPTION.value : 'last-edited');

    const {agents} = useAgents();

    const agentCount = useMemo(
        () => agents.filter((agent) => selectedProjectId === 0 || +agent.projectId === selectedProjectId).length,
        [agents, selectedProjectId]
    );

    const {dataSyncs} = useDataSyncs();

    const dataSyncCount = useMemo(
        () =>
            dataSyncs.filter((dataSync) => selectedProjectId === 0 || +dataSync.projectId === selectedProjectId).length,
        [dataSyncs, selectedProjectId]
    );

    const {apps, appsEnabled} = useWorkspaceApps();

    const appCount = useMemo(
        () => apps.filter((app) => selectedProjectId === 0 || +app.projectId === selectedProjectId).length,
        [apps, selectedProjectId]
    );

    const filteredWorkflowsList = useMemo(
        () => getFilteredWorkflows(workflows, effectiveSortBy, searchValue, codeWorkflowSource),
        [workflows, effectiveSortBy, searchValue, getFilteredWorkflows, codeWorkflowSource]
    );

    useEffect(() => {
        setIsLoading(projectWorkflowsLoading || allProjectsWorkflowsLoading || projectsLoading);
    }, [projectWorkflowsLoading, allProjectsWorkflowsLoading, projectsLoading]);

    useEffect(() => {
        if (selectedProjectId === 0) {
            void refetchProjects();
        }
    }, [selectedProjectId, refetchProjects]);

    useEffect(() => {
        setSelectedProjectId(!isNaN(projectId) ? projectId : 0);
    }, [projectId]);

    useEffect(() => {
        setActiveTab(getInitialTab(currentAgentId, currentDataSyncId, currentAppId));
    }, [currentAgentId, currentAppId, currentDataSyncId]);

    useEffect(() => {
        if (isLoading) {
            return;
        }

        const timeoutId = setTimeout(() => {
            searchInputRef.current?.focus();
        }, 50);

        return () => clearTimeout(timeoutId);
    }, [isLoading, selectedProjectId]);

    return (
        <aside className="flex h-full min-w-[355px] flex-col items-center gap-2 bg-surface-main px-4 pt-2.5">
            <div className="flex w-full flex-col gap-4">
                {projectsLoading ? (
                    <div className="flex items-center gap-2">
                        <Skeleton className="h-9 flex-1 rounded-md" />

                        <Skeleton className="size-9 rounded-md" />
                    </div>
                ) : (
                    projects && (
                        <div className="flex items-center gap-2">
                            <ProjectSelect
                                projectId={projectId}
                                projects={projects}
                                selectedProjectId={selectedProjectId}
                                setSelectedProjectId={setSelectedProjectId}
                            />

                            <DropdownMenu>
                                <Tooltip>
                                    <DropdownMenuTrigger asChild>
                                        <TooltipTrigger asChild>
                                            <Button
                                                aria-label="New Project"
                                                className="data-[state=open]:border-stroke-brand-secondary data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary"
                                                icon={<PlusIcon />}
                                                size="icon"
                                                variant="outline"
                                            />
                                        </TooltipTrigger>
                                    </DropdownMenuTrigger>

                                    <TooltipContent side="left">New Project</TooltipContent>
                                </Tooltip>

                                <DropdownMenuContent align="end">
                                    <DropdownMenuItem
                                        className="cursor-pointer"
                                        onClick={() => setShowProjectDialog(true)}
                                    >
                                        <PlusIcon className="mr-2 size-4" />
                                        From Scratch
                                    </DropdownMenuItem>

                                    {workflowTemplatesEnabled && (
                                        <DropdownMenuItem
                                            className="cursor-pointer"
                                            onClick={() => navigate('/automation/projects/templates')}
                                        >
                                            <LayoutTemplateIcon className="mr-2 size-4" />
                                            From Template
                                        </DropdownMenuItem>
                                    )}

                                    <DropdownMenuItem
                                        className="cursor-pointer"
                                        onClick={() => projectFileInputRef.current?.click()}
                                    >
                                        <UploadIcon className="mr-2 size-4" />
                                        Import Project
                                    </DropdownMenuItem>
                                </DropdownMenuContent>
                            </DropdownMenu>
                        </div>
                    )
                )}

                <Tabs onValueChange={(value) => setActiveTab(value as ProjectsLeftSidebarTabType)} value={activeTab}>
                    <TabsList className="w-full">
                        <TabsTrigger className="flex-1 px-1.5" value="workflows">
                            Workflows ({workflows?.length ?? 0})
                        </TabsTrigger>

                        <TabsTrigger className="relative flex-1 px-1.5" value="agents">
                            {`Agents (${agentCount})`}

                            <BetaBadge className="absolute -top-1.5 right-0 bg-background px-[3px] py-0 text-[7px] leading-[9px]" />
                        </TabsTrigger>

                        <TabsTrigger className="relative flex-1 px-1.5" value="dataSyncs">
                            {`Data Syncs (${dataSyncCount})`}

                            <BetaBadge className="absolute -top-1.5 right-0 bg-background px-[3px] py-0 text-[7px] leading-[9px]" />
                        </TabsTrigger>

                        {appsEnabled && (
                            <TabsTrigger className="flex-1 px-1.5" value="apps">
                                {`Apps (${appCount})`}
                            </TabsTrigger>
                        )}
                    </TabsList>
                </Tabs>

                {activeTab === 'workflows' && (
                    <WorkflowsListFilter
                        ref={searchInputRef}
                        searchValue={searchValue}
                        setSearchValue={setSearchValue}
                        setSortBy={setSortBy}
                        sortBy={effectiveSortBy}
                        sortOptions={codeWorkflowSortShown ? CODE_WORKFLOW_SORT_OPTIONS : SORT_OPTIONS}
                    />
                )}

                {activeTab === 'agents' && (
                    <WorkflowsListFilter
                        searchPlaceholder="Search agents"
                        searchValue={agentSearchValue}
                        setSearchValue={setAgentSearchValue}
                        setSortBy={setAgentSortBy}
                        sortBy={agentSortBy}
                        sortTooltip="Sort agents"
                    />
                )}

                {activeTab === 'agents' && selectedProject && (
                    <ProjectAgentCreationActions placement="sidebar" project={selectedProject} />
                )}

                {activeTab === 'dataSyncs' && selectedProject && (
                    <ProjectDataSyncCreationActions placement="sidebar" project={selectedProject} />
                )}

                {activeTab === 'apps' && selectedProject && (
                    <ProjectAppCreationActions placement="sidebar" project={selectedProject} />
                )}

                {activeTab === 'workflows' && !targetProject?.codeWorkflow && (
                    <ButtonGroup className="w-full">
                        <Button
                            className="flex-1 [&_svg]:size-5"
                            icon={<PlusIcon />}
                            label="New Workflow"
                            onClick={() => setShowWorkflowDialog(true)}
                            variant="secondary"
                        />

                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label="More workflow options"
                                    className="data-[state=open]:border-stroke-brand-secondary data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary [&_svg]:size-5"
                                    icon={
                                        isImportingN8nWorkflow ? (
                                            <LoaderCircleIcon className="animate-spin text-primary" />
                                        ) : (
                                            <ChevronDownIcon />
                                        )
                                    }
                                    size="icon"
                                    variant="secondary"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                {workflowTemplatesEnabled && (
                                    <DropdownMenuItem
                                        className="cursor-pointer"
                                        onClick={() => navigate(`/automation/projects/${targetProjectId}/templates`)}
                                    >
                                        <LayoutTemplateIcon /> From Template
                                    </DropdownMenuItem>
                                )}

                                <DropdownMenuItem
                                    className="cursor-pointer"
                                    onClick={() => workflowFileInputRef.current?.click()}
                                >
                                    <UploadIcon /> Import Workflow
                                </DropdownMenuItem>

                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <span className="block">
                                            <DropdownMenuItem
                                                className="cursor-pointer"
                                                disabled={importN8nWorkflowDisabled}
                                                onClick={() => n8nWorkflowFileInputRef.current?.click()}
                                            >
                                                <UploadIcon /> Import n8n Workflow
                                            </DropdownMenuItem>
                                        </span>
                                    </TooltipTrigger>

                                    {importN8nWorkflowDisabled && (
                                        <TooltipContent>Enable an AI provider to import n8n workflows.</TooltipContent>
                                    )}
                                </Tooltip>
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </ButtonGroup>
                )}
            </div>

            <ScrollArea className="mb-3 min-h-0 w-full flex-1 [&_[data-radix-scroll-area-viewport]>div]:block!">
                {isLoading && <WorkflowsListSkeleton />}

                {!isLoading && activeTab === 'workflows' && (
                    <ul className={selectedProjectId === 0 ? 'flex flex-col gap-4' : 'flex flex-col gap-1'}>
                        {selectedProjectId === 0 &&
                            (projects ? (
                                projects.map((project) => (
                                    <ProjectWorkflowsList
                                        calculateTimeDifference={calculateTimeDifference}
                                        currentWorkflowId={currentWorkflowId}
                                        filteredWorkflowsList={filteredWorkflowsList}
                                        findProjectIdByWorkflow={findProjectIdByWorkflow}
                                        key={project.id}
                                        onProjectClick={onProjectClick}
                                        project={project}
                                        setSelectedProjectId={setSelectedProjectId}
                                    />
                                ))
                            ) : (
                                <span className="w-full py-2 text-sm text-muted-foreground">No workflows found</span>
                            ))}

                        {selectedProjectId !== 0 && filteredWorkflowsList.length > 0 ? (
                            filteredWorkflowsList.map((workflow) => (
                                <WorkflowsListItem
                                    calculateTimeDifference={calculateTimeDifference}
                                    currentWorkflowId={currentWorkflowId}
                                    findProjectIdByWorkflow={findProjectIdByWorkflow}
                                    key={workflow.id}
                                    onProjectClick={onProjectClick}
                                    project={selectedProject}
                                    setSelectedProjectId={setSelectedProjectId}
                                    workflow={workflow}
                                />
                            ))
                        ) : (
                            <span className="w-full py-2 text-sm text-muted-foreground">No workflows found</span>
                        )}
                    </ul>
                )}

                {!isLoading && activeTab === 'agents' && (
                    <ProjectAgentsList
                        calculateTimeDifference={calculateTimeDifference}
                        currentAgentId={currentAgentId}
                        emptyMessage="No agents yet."
                        projectId={selectedProjectId}
                        searchValue={agentSearchValue}
                        sortBy={agentSortBy}
                    />
                )}

                {!isLoading && activeTab === 'dataSyncs' && (
                    <ProjectDataSyncsList
                        calculateTimeDifference={calculateTimeDifference}
                        currentDataSyncId={currentDataSyncId}
                        emptyMessage="No data syncs yet."
                        projectId={selectedProjectId}
                    />
                )}

                {!isLoading && activeTab === 'apps' && (
                    <ProjectAppsList
                        calculateTimeDifference={calculateTimeDifference}
                        currentAppId={currentAppId}
                        emptyMessage="No apps yet."
                        projectId={selectedProjectId}
                    />
                )}
            </ScrollArea>

            {showProjectDialog && <ProjectDialog onClose={() => setShowProjectDialog(false)} project={undefined} />}

            {showWorkflowDialog && (
                <WorkflowDialog
                    createWorkflowMutation={createProjectWorkflowMutation}
                    onClose={() => setShowWorkflowDialog(false)}
                    parentId={targetProjectId}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                />
            )}

            <input
                accept=".json,.yaml,.yml"
                className="hidden"
                onChange={handleWorkflowFileChange}
                ref={workflowFileInputRef}
                type="file"
            />

            <input
                accept=".json"
                className="hidden"
                onChange={handleN8nWorkflowFileChange}
                ref={n8nWorkflowFileInputRef}
                type="file"
            />

            <input
                accept=".zip"
                className="hidden"
                onChange={(event) => handleImportProject(event, currentWorkspaceId!, importProjectMutation)}
                ref={projectFileInputRef}
                type="file"
            />
        </aside>
    );
};

export default ProjectsLeftSidebar;
