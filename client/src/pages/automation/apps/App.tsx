import '@/shared/styles/dropdownMenu.css';
import Button from '@/components/Button/Button';
import PageLoader from '@/components/PageLoader';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import AppActivityTab from '@/pages/automation/apps/components/AppActivityTab';
import AppDeleteDialog from '@/pages/automation/apps/components/AppDeleteDialog';
import AppDialog from '@/pages/automation/apps/components/AppDialog';
import AppDraftPanel from '@/pages/automation/apps/components/AppDraftPanel';
import AppNeedsEditor from '@/pages/automation/apps/components/AppNeedsEditor';
import AppPreviewTab from '@/pages/automation/apps/components/AppPreviewTab';
import AppStatusSwitch from '@/pages/automation/apps/components/AppStatusSwitch';
import AppVersionsTab from '@/pages/automation/apps/components/AppVersionsTab';
import {APP_DEPLOY_SCOPE, APP_KIND_LABELS, APP_MANAGE_SCOPE} from '@/pages/automation/apps/constants';
import ProjectBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectBreadcrumb';
import ProjectHistoryButton from '@/pages/automation/project/components/project-header/components/ProjectHistoryButton';
import ProjectItemSelect from '@/pages/automation/project/components/project-header/components/ProjectItemSelect';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import ProjectsLeftSidebar from '@/pages/automation/project/components/projects-sidebar/ProjectsLeftSidebar';
import useProjectOfItem from '@/pages/automation/project/hooks/useProjectOfItem';
import useProjectsLeftSidebarStore from '@/pages/automation/project/stores/useProjectsLeftSidebarStore';
import LeftSidebarButton from '@/shared/layout/LeftSidebarButton';
import {Project} from '@/shared/middleware/automation/configuration';
import {
    App as AppType,
    AppKind,
    AppVersionsQuery,
    EnvironmentEnum,
    useAppPreviewQuery,
    useAppQuery,
    useMyWorkspaceScopesQuery,
} from '@/shared/middleware/graphql';
import {useGetProjectWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, TrashIcon} from 'lucide-react';
import {useState} from 'react';
import {useNavigate, useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const AppDetail = () => {
    const [activeTab, setActiveTab] = useState('draft');
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);

    const {projectLeftSidebarOpen, setProjectLeftSidebarOpen} = useProjectsLeftSidebarStore(
        useShallow((state) => ({
            projectLeftSidebarOpen: state.projectLeftSidebarOpen,
            setProjectLeftSidebarOpen: state.setProjectLeftSidebarOpen,
        }))
    );

    const navigate = useNavigate();

    const queryClient = useQueryClient();

    const {appId = '', projectId} = useParams<{appId: string; projectId: string}>();

    const {data, dataUpdatedAt, error, isLoading} = useAppQuery({id: appId}, {enabled: !!appId});

    const app = data?.app as AppType | undefined;

    const project = useProjectOfItem({itemUpdatedAt: dataUpdatedAt, projectId: app?.projectId});

    const {data: projectWorkflows} = useGetProjectWorkflowsQuery(Number(app?.projectId ?? 0), !!app);

    const {data: scopesData, isLoading: scopesLoading} = useMyWorkspaceScopesQuery(
        {environment: EnvironmentEnum.Development, workspaceId: app?.workspaceId ?? ''},
        {enabled: !!app?.workspaceId}
    );

    const {data: previewData} = useAppPreviewQuery(
        {appId},
        {enabled: !!appId && (scopesData?.myWorkspaceScopes ?? []).includes(APP_MANAGE_SCOPE)}
    );

    const developmentScopes = scopesData?.myWorkspaceScopes ?? [];

    const canManage = developmentScopes.includes(APP_MANAGE_SCOPE);

    const canDeploy = developmentScopes.includes(APP_DEPLOY_SCOPE);

    const previewAppInstance = previewData?.appPreview?.appInstance;

    const leavePage = (firstProjectWorkflowId?: number) =>
        navigate(
            app && firstProjectWorkflowId !== undefined
                ? `/automation/projects/${app.projectId}/project-workflows/${firstProjectWorkflowId}`
                : '/automation/projects'
        );

    const handleDeleted = () => leavePage(projectWorkflows?.[0]?.projectWorkflowId);

    const handleProjectRestored = (restoredProject: Project, projectVersion: number) => {
        const appVersions = queryClient.getQueryData<AppVersionsQuery>(['appVersions', {appId}])?.appVersions;

        if (appVersions && !appVersions.some((appVersion) => appVersion.projectVersion === projectVersion)) {
            return leavePage(restoredProject.projectWorkflowIds?.[0]);
        }
    };

    return (
        <div className="flex size-full">
            <div
                className={twMerge(
                    'h-full w-[355px] shrink-0 transition-[margin-left,opacity] duration-300 ease-[cubic-bezier(0.33,1,0.68,1)]',
                    projectLeftSidebarOpen ? 'ml-0 opacity-100' : 'ml-[-355px] opacity-0'
                )}
            >
                <ProjectsLeftSidebar
                    currentAppId={appId}
                    currentWorkflowId=""
                    onProjectClick={(clickedProjectId, projectWorkflowId) =>
                        navigate(`/automation/projects/${clickedProjectId}/project-workflows/${projectWorkflowId}`)
                    }
                    projectId={Number(projectId ?? 0)}
                />
            </div>

            <div className="flex min-w-0 flex-1 flex-col">
                <header className="flex items-center justify-between gap-2 px-4 py-2">
                    <div className="flex min-w-0 items-center gap-2">
                        <LeftSidebarButton
                            onLeftSidebarOpenClick={() => setProjectLeftSidebarOpen(!projectLeftSidebarOpen)}
                        />

                        {project && app && (
                            <ProjectBreadcrumb
                                itemSelect={
                                    <ProjectItemSelect
                                        currentAppId={app.id}
                                        currentLabel={app.name}
                                        onWorkflowValueChange={(projectWorkflowId) =>
                                            navigate(
                                                `/automation/projects/${project.id}/project-workflows/${projectWorkflowId}`
                                            )
                                        }
                                        projectId={project.id!}
                                        projectWorkflows={projectWorkflows ?? []}
                                    />
                                }
                                project={project}
                            />
                        )}

                        {app && (
                            <span className="shrink-0 text-sm text-content-neutral-secondary">
                                {APP_KIND_LABELS[app.kind]}
                            </span>
                        )}
                    </div>

                    {app && canManage && (
                        <div className="flex shrink-0 items-center gap-2">
                            <AppStatusSwitch app={app} />

                            {project && <ProjectPublishDeployButtons project={project} />}

                            {project && (
                                <ProjectHistoryButton onProjectRestored={handleProjectRestored} project={project} />
                            )}

                            <DropdownMenu>
                                <DropdownMenuTrigger asChild>
                                    <Button
                                        aria-label="App actions"
                                        icon={<EllipsisVerticalIcon />}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </DropdownMenuTrigger>

                                <DropdownMenuContent align="end" className="p-0">
                                    <DropdownMenuItem
                                        className="dropdown-menu-item"
                                        onClick={() => setShowEditDialog(true)}
                                    >
                                        <EditIcon /> Edit
                                    </DropdownMenuItem>

                                    <DropdownMenuSeparator className="m-0" />

                                    <DropdownMenuItem
                                        className="dropdown-menu-item-destructive"
                                        onClick={() => setShowDeleteDialog(true)}
                                        variant="destructive"
                                    >
                                        <TrashIcon /> Delete
                                    </DropdownMenuItem>
                                </DropdownMenuContent>
                            </DropdownMenu>
                        </div>
                    )}
                </header>

                <PageLoader errors={[error as Error | null]} loading={isLoading || scopesLoading}>
                    {app && (
                        <div className="min-h-0 flex-1 overflow-y-auto p-4 pt-1" key={app.id}>
                            {!canManage && (
                                <div className="flex flex-col gap-4">
                                    <p className="text-sm text-content-neutral-secondary">
                                        Only people who can manage apps in Development see the draft, the needs and the
                                        preview of an app. You can see its published versions.
                                    </p>

                                    <AppVersionsTab app={app} />
                                </div>
                            )}

                            {canManage && (
                                <Tabs onValueChange={setActiveTab} value={activeTab}>
                                    <TabsList className="mb-4">
                                        <TabsTrigger value="draft">Draft</TabsTrigger>

                                        <TabsTrigger value="needs">Needs</TabsTrigger>

                                        <TabsTrigger value="preview">Preview</TabsTrigger>

                                        {app.kind === AppKind.Standalone && (
                                            <TabsTrigger value="versions">Versions</TabsTrigger>
                                        )}

                                        <TabsTrigger value="activity">Activity</TabsTrigger>
                                    </TabsList>

                                    <TabsContent value="draft">
                                        <AppDraftPanel
                                            app={app}
                                            canDeploy={canDeploy}
                                            onOpenNeeds={() => setActiveTab('needs')}
                                            previewAppInstanceId={previewAppInstance?.id}
                                        />
                                    </TabsContent>

                                    <TabsContent value="needs">
                                        <AppNeedsEditor app={app} />
                                    </TabsContent>

                                    <TabsContent value="preview">
                                        <AppPreviewTab app={app} />
                                    </TabsContent>

                                    {app.kind === AppKind.Standalone && (
                                        <TabsContent value="versions">
                                            <AppVersionsTab app={app} />
                                        </TabsContent>
                                    )}

                                    <TabsContent value="activity">
                                        {previewAppInstance ? (
                                            <AppActivityTab appId={app.id} appInstance={previewAppInstance} />
                                        ) : (
                                            <p className="text-sm text-content-neutral-secondary">
                                                The app has no preview yet, so there is no activity to show.
                                            </p>
                                        )}
                                    </TabsContent>
                                </Tabs>
                            )}

                            {showEditDialog && (
                                <AppDialog
                                    app={app}
                                    onOpenChange={(nextOpen) => {
                                        if (!nextOpen) {
                                            setShowEditDialog(false);
                                        }
                                    }}
                                    open={showEditDialog}
                                />
                            )}

                            {showDeleteDialog && (
                                <AppDeleteDialog
                                    app={app}
                                    onClose={() => setShowDeleteDialog(false)}
                                    onDeleted={handleDeleted}
                                    open={showDeleteDialog}
                                />
                            )}
                        </div>
                    )}
                </PageLoader>
            </div>
        </div>
    );
};

export default AppDetail;
