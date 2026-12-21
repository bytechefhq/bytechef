import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import PageLoader from '@/components/PageLoader';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AgentsFilterLeftSidebarNav, {
    getAgentsFilter,
} from '@/pages/automation/agents/components/AgentsFilterLeftSidebarNav';
import DataSyncsFilterLeftSidebarNav, {
    getDataSyncsFilter,
} from '@/pages/automation/data-syncs/components/DataSyncsFilterLeftSidebarNav';
import ProjectDeploymentsEmptyState from '@/pages/automation/project-deployments/components/ProjectDeploymentsEmptyState';
import isScheduleTrigger from '@/pages/automation/project-deployments/components/agent-deployment-channel-list/isScheduleTrigger';
import ProjectDeploymentDialog from '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import useAgentDeployments from '@/pages/automation/project-deployments/hooks/useAgentDeployments';
import useDataSyncDeployments from '@/pages/automation/project-deployments/hooks/useDataSyncDeployments';
import getContentFilterTitle from '@/pages/automation/projects/utils/getContentFilterTitle';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {
    LIST_BODY_CLASS_NAME,
    LIST_CONTAINER_CLASS_NAME,
    LIST_GROUP_HEADER_CLASS_NAME,
} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {DataSyncTriggerType} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectDeploymentTagsQuery} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {AlertTriangleIcon, FolderIcon, RefreshCwIcon, TagIcon} from 'lucide-react';
import {ReactNode, useMemo, useRef, useState} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import DeploymentListSkeleton, {DeploymentListColumnHeader} from './components/DeploymentListSkeleton';
import DeploymentRow from './components/DeploymentRow';
import {useLatestPublishedVersions} from './hooks/useLatestPublishedVersions';
import {
    DEFAULT_DEPLOYMENT_SORT,
    DEFAULT_DEPLOYMENT_SORT_DIRECTIONS,
    DEPLOYMENT_SORT_KEYS,
    DEPLOYMENT_SORT_KEY_LABELS,
    DEPLOYMENT_STATUS_FILTERS,
    DEPLOYMENT_STATUS_FILTER_LABELS,
    type DeploymentGroupFreezeI,
    type DeploymentSortKeyType,
    type DeploymentStatusFilterType,
    buildDeploymentGroups,
    countDeploymentsByStatusFilter,
    freezeDeploymentGroups,
    getDeploymentAttention,
    getDeploymentSortDirectionLabel,
    groupDeploymentsByProject,
    matchesDeploymentSearch,
    matchesDeploymentStatusFilter,
    sortDeployments,
} from './utils/deploymentStatus';

const EMPTY_STATUS_FILTER_MESSAGES: Record<DeploymentStatusFilterType, string> = {
    all: 'No deployments to show.',
    attention: 'Nothing needs attention.',
    disabled: 'Every deployment is enabled.',
    enabled: 'No deployment is enabled.',
    updateAvailable: 'Every deployment runs the latest published version.',
};

interface GroupFreezeStateI {
    awaitingRefetch: boolean;
    freeze: DeploymentGroupFreezeI;
    key: string;
    request: number;
    source: ProjectDeployment[];
}

const ProjectDeployments2 = () => {
    const [searchParams] = useSearchParams();

    const location = useLocation();

    const [freezeRequest, setFreezeRequest] = useState(0);
    const [groupFreezeState, setGroupFreezeState] = useState<GroupFreezeStateI | undefined>();
    const [listSearchText, setListSearchText] = useState('');
    const [openDeploymentIds, setOpenDeploymentIds] = useState<Set<number>>(() => {
        const projectDeploymentId = (location.state as {projectDeploymentId?: number} | null)?.projectDeploymentId;

        return new Set(projectDeploymentId ? [projectDeploymentId] : []);
    });
    const [searchText, setSearchText] = useState('');

    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canCreateDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_CREATE');

    useSlashToSearch(searchInputRef);

    const projectIdParam = searchParams.get('projectId');
    const tagIdParam = searchParams.get('tagId');

    const currentProjectId = projectIdParam ? Number.parseInt(projectIdParam) : undefined;
    const currentTagId = tagIdParam ? Number.parseInt(tagIdParam) : undefined;

    const agentsFilter = getAgentsFilter(searchParams);
    const dataSyncsFilter = getDataSyncsFilter(searchParams);

    const contentFilterSearchParam = agentsFilter
        ? `agents=${agentsFilter}`
        : dataSyncsFilter
          ? `dataSyncs=${dataSyncsFilter}`
          : undefined;

    const contentFilterSuffix = contentFilterSearchParam ? `&${contentFilterSearchParam}` : '';

    const hasSidebarFilter =
        currentProjectId !== undefined || currentTagId !== undefined || contentFilterSearchParam !== undefined;

    const statusFilter = parseListFilter<DeploymentStatusFilterType>(
        searchParams.get('status'),
        DEPLOYMENT_STATUS_FILTERS,
        'all'
    );
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByProject = searchParams.get('group') !== 'none';

    const {
        data: projects,
        error: projectsError,
        isLoading: projectsIsLoading,
    } = useGetWorkspaceProjectsQuery({
        apiCollections: false,
        id: currentWorkspaceId!,
        includeAllFields: false,
        projectDeployments: true,
    });

    const {
        data: projectDeployments,
        error: projectDeploymentsError,
        isFetchedAfterMount: projectDeploymentsIsFetchedAfterMount,
        isFetching: projectDeploymentsIsFetching,
        isLoading: projectDeploymentsIsLoading,
        refetch: refetchProjectDeployments,
    } = useGetWorkspaceProjectDeploymentsQuery({
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
        projectId: currentProjectId,
        tagId: currentTagId,
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {
        data: tags,
        error: tagsError,
        isLoading: tagsIsLoading,
    } = useGetProjectDeploymentTagsQuery({
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
    });

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const {agentDeployments, agentDeploymentsError, agentDeploymentsIsLoading} = useAgentDeployments();

    const {dataSyncDeployments, dataSyncDeploymentsError, dataSyncDeploymentsIsLoading} = useDataSyncDeployments();

    const listIsLoading =
        projectsIsLoading ||
        projectDeploymentsIsLoading ||
        tagsIsLoading ||
        (!!agentsFilter && agentDeploymentsIsLoading) ||
        (!!dataSyncsFilter && dataSyncDeploymentsIsLoading);

    const filteredDeployments = useMemo(() => {
        if (agentsFilter) {
            const agentProjectDeploymentIds = new Set(
                agentDeployments
                    .filter(
                        (agentDeployment) =>
                            agentsFilter === 'all' ||
                            agentDeployment.workflows.some((workflow) => workflow.triggers.some(isScheduleTrigger))
                    )
                    .map((agentDeployment) => +agentDeployment.id)
            );

            return projectDeployments?.filter((projectDeployment) =>
                agentProjectDeploymentIds.has(projectDeployment.id!)
            );
        }

        if (!dataSyncsFilter) {
            return projectDeployments;
        }

        const dataSyncProjectDeploymentIds = new Set(
            dataSyncDeployments
                .filter(
                    (dataSyncDeployment) =>
                        dataSyncsFilter === 'all' || dataSyncDeployment.triggerType === DataSyncTriggerType.Schedule
                )
                .map((dataSyncDeployment) => +dataSyncDeployment.id)
        );

        return projectDeployments?.filter((projectDeployment) =>
            dataSyncProjectDeploymentIds.has(projectDeployment.id!)
        );
    }, [agentDeployments, agentsFilter, dataSyncDeployments, dataSyncsFilter, projectDeployments]);

    const maxRowCount = projectDeployments?.length ?? 0;

    const {updateListSearchParams} = useListSearchParams(maxRowCount);

    const latestPublishedVersions = useLatestPublishedVersions(projectDeployments);

    const sort = useMemo(
        () =>
            parseSort<DeploymentSortKeyType>(
                sortKeyParam,
                sortDirectionParam,
                DEPLOYMENT_SORT_KEYS,
                DEFAULT_DEPLOYMENT_SORT,
                DEFAULT_DEPLOYMENT_SORT_DIRECTIONS
            ),
        [sortDirectionParam, sortKeyParam]
    );

    const searchedDeployments = useMemo(
        () =>
            (filteredDeployments ?? []).filter((projectDeployment) =>
                matchesDeploymentSearch(projectDeployment, projects, listSearchText)
            ),
        [filteredDeployments, listSearchText, projects]
    );

    const freezeKey = [
        statusFilter,
        listSearchText,
        sort.key,
        sort.direction,
        groupByProject,
        currentProjectId,
        currentTagId,
        contentFilterSearchParam,
        currentEnvironmentId,
        projectDeploymentsIsFetchedAfterMount,
    ].join('|');

    if (projectDeployments) {
        const requestChanged = groupFreezeState !== undefined && groupFreezeState.request !== freezeRequest;
        const refetchLanded = groupFreezeState?.awaitingRefetch && groupFreezeState.source !== projectDeployments;

        if (groupFreezeState?.key !== freezeKey || requestChanged || refetchLanded) {
            setGroupFreezeState({
                awaitingRefetch: requestChanged,
                freeze: freezeDeploymentGroups(projectDeployments),
                key: freezeKey,
                request: freezeRequest,
                source: projectDeployments,
            });
        }
    }

    const groupFreeze = groupFreezeState?.freeze;

    const statusCounts = useMemo(
        () => countDeploymentsByStatusFilter(searchedDeployments, latestPublishedVersions, groupFreeze),
        [groupFreeze, latestPublishedVersions, searchedDeployments]
    );

    const visibleDeployments = useMemo(
        () =>
            sortDeployments(
                searchedDeployments.filter((projectDeployment) =>
                    matchesDeploymentStatusFilter(projectDeployment, latestPublishedVersions, statusFilter, groupFreeze)
                ),
                sort
            ),
        [groupFreeze, latestPublishedVersions, searchedDeployments, sort, statusFilter]
    );

    const visibleDeploymentIds = useMemo(
        () => (listIsLoading ? undefined : visibleDeployments.map((projectDeployment) => projectDeployment.id)),
        [listIsLoading, visibleDeployments]
    );

    const {arrivedId: arrivedProjectDeploymentId} = useListArrival({
        itemIds: visibleDeploymentIds,
        itemName: 'deployment',
        onArrive: (projectDeploymentId) =>
            setOpenDeploymentIds(
                (previousOpenDeploymentIds) => new Set([...previousOpenDeploymentIds, +projectDeploymentId])
            ),
        paramName: 'projectDeploymentId',
    });

    const deploymentGroups = useMemo(
        () => buildDeploymentGroups(visibleDeployments, groupFreeze),
        [groupFreeze, visibleDeployments]
    );

    const pageTitle = useMemo(() => {
        let filterTitle: string | undefined;

        if (currentProjectId !== undefined) {
            filterTitle = projects?.find((project) => project.id === currentProjectId)?.name ?? 'Project';
        } else if (currentTagId !== undefined) {
            const tagName = tags?.find((tag) => tag.id === currentTagId)?.name;

            filterTitle = tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return getContentFilterTitle({
            agentsFilter,
            allTitle: 'All deployments',
            dataSyncsFilter,
            entityTitle: 'Deployments',
            filterTitle,
        });
    }, [agentsFilter, currentProjectId, currentTagId, dataSyncsFilter, projects, tags]);

    const handleOpenChange = (projectDeploymentId: number, open: boolean) =>
        setOpenDeploymentIds((previousOpenDeploymentIds) => {
            const nextOpenDeploymentIds = new Set(previousOpenDeploymentIds);

            if (open) {
                nextOpenDeploymentIds.add(projectDeploymentId);
            } else {
                nextOpenDeploymentIds.delete(projectDeploymentId);
            }

            return nextOpenDeploymentIds;
        });

    const handleDeploymentCreated = (projectDeploymentId: number) => handleOpenChange(projectDeploymentId, true);

    const handleRefreshClick = () => {
        setFreezeRequest((previousFreezeRequest) => previousFreezeRequest + 1);

        void refetchProjectDeployments();
    };

    const handleRowChanged = () =>
        runListViewTransition(
            () => setFreezeRequest((previousFreezeRequest) => previousFreezeRequest + 1),
            maxRowCount
        );

    const handleStatusFilterChange = (nextStatusFilter: DeploymentStatusFilterType) =>
        updateListSearchParams({status: nextStatusFilter === 'all' ? undefined : nextStatusFilter});

    const handleSortChange = (nextSort: ListSortI<DeploymentSortKeyType>) =>
        updateListSearchParams({
            dir:
                nextSort.direction === DEFAULT_DEPLOYMENT_SORT_DIRECTIONS[nextSort.key]
                    ? undefined
                    : nextSort.direction,
            sort: nextSort.key === DEFAULT_DEPLOYMENT_SORT.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: DeploymentSortKeyType) =>
        handleSortChange(getNextSort(sort, key, DEFAULT_DEPLOYMENT_SORT_DIRECTIONS));

    const handleGroupByProjectChange = (nextGroupByProject: boolean) =>
        updateListSearchParams({group: nextGroupByProject ? undefined : 'none'});

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), maxRowCount);
    };

    const handleClearListFilters = () => {
        setSearchText('');
        setListSearchText('');

        handleStatusFilterChange('all');
    };

    const renderDeploymentRow = (projectDeployment: ProjectDeployment, nested: boolean) => {
        const projectTagIds = projectDeployment.tags?.map((tag) => tag.id);

        return (
            <DeploymentRow
                arrived={String(projectDeployment.id) === arrivedProjectDeploymentId}
                attention={getDeploymentAttention(projectDeployment)}
                componentDefinitions={componentDefinitions}
                key={projectDeployment.id}
                latestPublishedVersion={
                    projectDeployment.projectId !== undefined
                        ? latestPublishedVersions.get(projectDeployment.projectId)
                        : undefined
                }
                nested={nested}
                onChanged={handleRowChanged}
                onOpenChange={(open) => handleOpenChange(projectDeployment.id!, open)}
                open={openDeploymentIds.has(projectDeployment.id!)}
                project={projects?.find((project) => project.id === projectDeployment.projectId)}
                projectDeployment={projectDeployment}
                remainingTags={tags?.filter((tag) => !projectTagIds?.includes(tag.id))}
                taskDispatcherDefinitions={taskDispatcherDefinitions}
            />
        );
    };

    const renderDeploymentRows = (deployments: ProjectDeployment[], pinned: boolean): ReactNode => {
        if (!groupByProject || pinned) {
            return deployments.map((projectDeployment) => renderDeploymentRow(projectDeployment, false));
        }

        return groupDeploymentsByProject(deployments, projects).map((projectGroup) => (
            <li
                className="border-b border-stroke-neutral-secondary last:border-b-0"
                key={projectGroup.projectId ?? 'none'}
            >
                <GroupHeader
                    count={projectGroup.deployments.length}
                    icon={<FolderIcon aria-hidden="true" className="size-4 flex-none text-content-neutral-secondary" />}
                    label={projectGroup.projectName}
                    viewTransitionName={`deployment-project-${projectGroup.projectId ?? 'none'}`}
                />

                <ul aria-label={projectGroup.projectName}>
                    {projectGroup.deployments.map((projectDeployment) => renderDeploymentRow(projectDeployment, true))}
                </ul>
            </li>
        ));
    };

    const isFirstRun = !hasSidebarFilter && projectDeployments?.length === 0;
    return (
        <LayoutContainer
            header={
                listIsLoading ? (
                    <ListHeaderSkeleton />
                ) : (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            filteredDeployments &&
                            filteredDeployments.length > 0 && (
                                <div className="flex items-center gap-x-2">
                                    <ListToolbar
                                        attentionFilter="attention"
                                        counts={statusCounts}
                                        defaultSortDirections={DEFAULT_DEPLOYMENT_SORT_DIRECTIONS}
                                        filterLabels={DEPLOYMENT_STATUS_FILTER_LABELS}
                                        filters={DEPLOYMENT_STATUS_FILTERS}
                                        groupLabel="Group by project"
                                        grouped={groupByProject}
                                        onFilterChange={handleStatusFilterChange}
                                        onGroupedChange={handleGroupByProjectChange}
                                        onSearchTextChange={handleSearchTextChange}
                                        onSortChange={handleSortChange}
                                        searchInputRef={searchInputRef}
                                        searchLabel="Search deployments"
                                        searchPlaceholder="Search deployments or projects"
                                        searchText={searchText}
                                        sort={sort}
                                        sortDirectionLabel={getDeploymentSortDirectionLabel}
                                        sortKeyLabels={DEPLOYMENT_SORT_KEY_LABELS}
                                        sortKeys={DEPLOYMENT_SORT_KEYS}
                                        statusFilter={statusFilter}
                                    />

                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <Button
                                                aria-label="Refresh deployments"
                                                disabled={projectDeploymentsIsFetching}
                                                icon={
                                                    <RefreshCwIcon
                                                        className={twMerge(
                                                            projectDeploymentsIsFetching && 'animate-spin'
                                                        )}
                                                    />
                                                }
                                                onClick={handleRefreshClick}
                                                size="icon"
                                                variant="ghost"
                                            />
                                        </TooltipTrigger>

                                        <TooltipContent>Refresh</TooltipContent>
                                    </Tooltip>

                                    {canCreateDeployment && (
                                        <ProjectDeploymentDialog
                                            onSuccess={handleDeploymentCreated}
                                            projectDeployment={
                                                {environmentId: currentEnvironmentId} as ProjectDeployment
                                            }
                                            redirectOnSubmit={false}
                                            triggerNode={<Button label="New Deployment" />}
                                        />
                                    )}
                                </div>
                            )
                        }
                        title={
                            isFirstRun ? (
                                'Deployments'
                            ) : (
                                <h1 className="flex items-baseline gap-2">
                                    <span className="truncate font-semibold">{pageTitle}</span>

                                    {filteredDeployments && (
                                        <span
                                            aria-label={`${filteredDeployments.length} ${filteredDeployments.length === 1 ? 'deployment' : 'deployments'}`}
                                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                        >
                                            {filteredDeployments.length}
                                        </span>
                                    )}
                                </h1>
                            )
                        }
                    />
                )
            }
            leftSidebarBody={
                <>
                    <LeftSidebarFilterNav
                        items={(projects ?? []).map((project) => ({
                            current: currentProjectId === project.id,
                            id: project.id!,
                            name: project.name,
                            toLink: `?projectId=${project.id}${contentFilterSuffix}`,
                        }))}
                        leadItem={{
                            current: !hasSidebarFilter,
                            name: 'All Projects',
                            toLink: contentFilterSearchParam ? `?${contentFilterSearchParam}` : '',
                        }}
                        loading={projectsIsLoading}
                        title="Projects"
                    />

                    <AgentsFilterLeftSidebarNav currentAgentsFilter={agentsFilter} />

                    <DataSyncsFilterLeftSidebarNav currentDataSyncsFilter={dataSyncsFilter} />

                    <LeftSidebarFilterNav
                        emptyMessage="No defined tags."
                        icon={<TagIcon className="mr-1 size-4" />}
                        items={(tags ?? []).map((tag) => ({
                            current: currentTagId === tag.id,
                            id: tag.id!,
                            name: tag.name,
                            toLink: `?tagId=${tag.id}${contentFilterSuffix}`,
                        }))}
                        loading={tagsIsLoading}
                        title="Tags"
                    />
                </>
            }
            leftSidebarHeader={<Header position="sidebar" title="Deployments" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader
                errors={[
                    agentsFilter ? agentDeploymentsError : null,
                    dataSyncsFilter ? dataSyncDeploymentsError : null,
                    projectsError,
                    projectDeploymentsError,
                    tagsError,
                ]}
                loading={false}
            >
                {listIsLoading ? (
                    <DeploymentListSkeleton />
                ) : filteredDeployments && filteredDeployments.length > 0 ? (
                    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
                        <style>{LIST_VIEW_TRANSITION_CSS}</style>

                        <WorkflowReadOnlyProvider value={{useGetComponentDefinitionsQuery}}>
                            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                                {visibleDeployments.length > 0 && (
                                    <DeploymentListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                                )}

                                {visibleDeployments.length > 0 ? (
                                    <ul>
                                        {deploymentGroups.map((deploymentGroup) =>
                                            deploymentGroup.kind === 'all' ? (
                                                <li key="all">
                                                    <ul aria-label="Deployments">
                                                        {renderDeploymentRows(deploymentGroup.deployments, false)}
                                                    </ul>
                                                </li>
                                            ) : (
                                                <li
                                                    className="border-b border-stroke-neutral-secondary last:border-b-0"
                                                    key={deploymentGroup.kind}
                                                >
                                                    <GroupHeader
                                                        count={deploymentGroup.deployments.length}
                                                        icon={
                                                            deploymentGroup.kind === 'attention' ? (
                                                                <AlertTriangleIcon
                                                                    aria-hidden="true"
                                                                    className="size-4 flex-none text-content-destructive-primary"
                                                                />
                                                            ) : undefined
                                                        }
                                                        label={
                                                            deploymentGroup.kind === 'attention'
                                                                ? 'Needs attention'
                                                                : 'Everything else'
                                                        }
                                                        viewTransitionName={`deployment-group-${deploymentGroup.kind}`}
                                                    />

                                                    <ul
                                                        aria-label={
                                                            deploymentGroup.kind === 'attention'
                                                                ? 'Needs attention'
                                                                : 'Everything else'
                                                        }
                                                    >
                                                        {renderDeploymentRows(
                                                            deploymentGroup.deployments,
                                                            deploymentGroup.kind === 'attention'
                                                        )}
                                                    </ul>
                                                </li>
                                            )
                                        )}
                                    </ul>
                                ) : (
                                    <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                                        <p className="text-sm text-content-neutral-secondary">
                                            {listSearchText
                                                ? `No deployments match “${listSearchText.trim()}”.`
                                                : EMPTY_STATUS_FILTER_MESSAGES[statusFilter]}
                                        </p>

                                        <Button
                                            label={
                                                listSearchText && statusFilter !== 'all'
                                                    ? 'Clear search and status'
                                                    : listSearchText
                                                      ? 'Clear search'
                                                      : 'Show all'
                                            }
                                            onClick={handleClearListFilters}
                                            size="sm"
                                            variant="outline"
                                        />
                                    </div>
                                )}
                            </div>

                            <ProjectDeploymentWorkflowExecutionsSheet />
                        </WorkflowReadOnlyProvider>
                    </div>
                ) : hasSidebarFilter ? (
                    <EmptyFilterResult entityName="project deployments" entityTitle="Project Deployments" />
                ) : (
                    <ProjectDeploymentsEmptyState
                        canCreateDeployment={canCreateDeployment}
                        onDeploymentCreated={handleDeploymentCreated}
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

interface GroupHeaderProps {
    count: number;
    icon?: ReactNode;
    label: string;
    viewTransitionName: string;
}

const GroupHeader = ({count, icon, label, viewTransitionName}: GroupHeaderProps) => (
    <h3 className={LIST_GROUP_HEADER_CLASS_NAME} style={{viewTransitionName}}>
        <span className="flex min-w-0 items-center gap-2">
            {icon}

            <span className="truncate text-sm font-semibold text-content-neutral-primary">{label}</span>

            <span className="text-xs text-content-neutral-secondary tabular-nums">{count}</span>
        </span>
    </h3>
);

export default ProjectDeployments2;
