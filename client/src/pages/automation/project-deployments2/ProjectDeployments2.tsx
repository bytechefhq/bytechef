import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import PageLoader from '@/components/PageLoader';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Skeleton} from '@/components/ui/skeleton';
import ProjectDeploymentsEmptyState from '@/pages/automation/project-deployments/components/ProjectDeploymentsEmptyState';
import ProjectDeploymentDialog from '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListToolbar, {LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetProjectDeploymentTagsQuery} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {
    AlertTriangleIcon,
    ArrowDownIcon,
    ArrowUpDownIcon,
    ArrowUpIcon,
    FolderIcon,
    RefreshCwIcon,
    TagIcon,
} from 'lucide-react';
import {ReactNode, useMemo, useRef, useState} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import DeploymentRow from './components/DeploymentRow';
import {DEPLOYMENT_ROW_AREA_CLASS_NAMES, DEPLOYMENT_ROW_GRID_CLASS_NAME} from './components/deploymentRowGrid';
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

const SKELETON_ROW_COUNT = 6;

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

    useSlashToSearch(searchInputRef);

    const projectIdParam = searchParams.get('projectId');
    const tagIdParam = searchParams.get('tagId');

    const currentProjectId = projectIdParam ? parseInt(projectIdParam) : undefined;
    const currentTagId = tagIdParam ? parseInt(tagIdParam) : undefined;

    const hasSidebarFilter = currentProjectId !== undefined || currentTagId !== undefined;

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

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetProjectDeploymentTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const listIsLoading = projectsIsLoading || projectDeploymentsIsLoading || tagsIsLoading;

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
            (projectDeployments ?? []).filter((projectDeployment) =>
                matchesDeploymentSearch(projectDeployment, projects, listSearchText)
            ),
        [listSearchText, projectDeployments, projects]
    );

    const freezeKey = [
        statusFilter,
        listSearchText,
        sort.key,
        sort.direction,
        groupByProject,
        currentProjectId,
        currentTagId,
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

    const deploymentGroups = useMemo(
        () => buildDeploymentGroups(visibleDeployments, groupFreeze),
        [groupFreeze, visibleDeployments]
    );

    const pageTitle = useMemo(() => {
        if (currentProjectId !== undefined) {
            return projects?.find((project) => project.id === currentProjectId)?.name ?? 'Project';
        }

        if (currentTagId !== undefined) {
            const tagName = tags?.find((tag) => tag.id === currentTagId)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All deployments';
    }, [currentProjectId, currentTagId, projects, tags]);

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

                <ul aria-label={projectGroup.projectName} role="list">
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
                            projectDeployments &&
                            projectDeployments.length > 0 && (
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

                                    <ProjectDeploymentDialog
                                        onSuccess={handleDeploymentCreated}
                                        projectDeployment={{environmentId: currentEnvironmentId} as ProjectDeployment}
                                        redirectOnSubmit={false}
                                        triggerNode={<Button label="New Deployment" />}
                                    />
                                </div>
                            )
                        }
                        title={
                            isFirstRun ? (
                                'Deployments'
                            ) : (
                                <h1 className="flex items-baseline gap-2">
                                    <span className="truncate font-semibold">{pageTitle}</span>

                                    {projectDeployments && (
                                        <span
                                            aria-label={`${projectDeployments.length} ${projectDeployments.length === 1 ? 'deployment' : 'deployments'}`}
                                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                        >
                                            {projectDeployments.length}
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
                            toLink: `?projectId=${project.id}`,
                        }))}
                        leadItem={{
                            current: !hasSidebarFilter,
                            name: 'All Projects',
                        }}
                        loading={projectsIsLoading}
                        title="Projects"
                    />

                    <LeftSidebarFilterNav
                        emptyMessage="No defined tags."
                        icon={<TagIcon className="mr-1 size-4" />}
                        items={(tags ?? []).map((tag) => ({
                            current: currentTagId === tag.id,
                            id: tag.id!,
                            name: tag.name,
                            toLink: `?tagId=${tag.id}`,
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
            <PageLoader errors={[projectsError, projectDeploymentsError, tagsError]} loading={false}>
                {listIsLoading ? (
                    <DeploymentListSkeleton />
                ) : projectDeployments && projectDeployments.length > 0 ? (
                    <div
                        className={twMerge(
                            LIST_CONTAINER_CLASS_NAME,
                            'flex w-full flex-col gap-3 self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5'
                        )}
                    >
                        <style>{LIST_VIEW_TRANSITION_CSS}</style>

                        <WorkflowReadOnlyProvider value={{useGetComponentDefinitionsQuery}}>
                            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                                {visibleDeployments.length > 0 && (
                                    <DeploymentListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                                )}

                                {visibleDeployments.length > 0 ? (
                                    <ul role="list">
                                        {deploymentGroups.map((deploymentGroup) =>
                                            deploymentGroup.kind === 'all' ? (
                                                <li key="all">
                                                    <ul aria-label="Deployments" role="list">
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
                                                        role="list"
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
                    <ProjectDeploymentsEmptyState onDeploymentCreated={handleDeploymentCreated} />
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
    <h3
        className={twMerge(
            DEPLOYMENT_ROW_GRID_CLASS_NAME,
            'min-h-10 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5'
        )}
        style={{viewTransitionName}}
    >
        <span className="col-[2/-1] flex min-w-0 items-center gap-2">
            {icon}

            <span className="truncate text-sm font-semibold text-content-neutral-primary">{label}</span>

            <span className="text-xs text-content-neutral-secondary tabular-nums">{count}</span>
        </span>
    </h3>
);

interface DeploymentListColumnHeaderProps {
    onColumnSortClick?: (key: DeploymentSortKeyType) => void;
    sort?: ListSortI<DeploymentSortKeyType>;
}

const COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

const DeploymentListColumnHeader = ({onColumnSortClick, sort}: DeploymentListColumnHeaderProps) => {
    const renderSortableColumn = (key: DeploymentSortKeyType) => {
        const label = DEPLOYMENT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        const isActive = sort.key === key;

        const nextDirection = isActive
            ? sort.direction === 'asc'
                ? 'desc'
                : 'asc'
            : DEFAULT_DEPLOYMENT_SORT_DIRECTIONS[key];

        let directionIcon = (
            <ArrowUpDownIcon
                aria-hidden="true"
                className="size-3 opacity-0 transition-opacity group-hover/sort:opacity-100 group-focus-visible/sort:opacity-100"
            />
        );

        if (isActive) {
            directionIcon =
                sort.direction === 'asc' ? (
                    <ArrowUpIcon aria-hidden="true" className="size-3" />
                ) : (
                    <ArrowDownIcon aria-hidden="true" className="size-3" />
                );
        }

        return (
            <button
                aria-label={`${label}: sort ${getDeploymentSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                aria-pressed={isActive}
                className={twMerge(
                    COLUMN_HEADER_TEXT_CLASS_NAME,
                    'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                    isActive && 'text-content-brand-primary hover:text-content-brand-primary'
                )}
                onClick={() => onColumnSortClick(key)}
                title={`Sort ${getDeploymentSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                type="button"
            >
                {label}

                {directionIcon}
            </button>
        );
    };

    return (
        <div
            className={twMerge(
                DEPLOYMENT_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.workflows, COLUMN_HEADER_TEXT_CLASS_NAME)}>
                Workflows
            </span>

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.tags, COLUMN_HEADER_TEXT_CLASS_NAME)}>Tags</span>

            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.version}>{renderSortableColumn('version')}</span>

            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.lastRun}>{renderSortableColumn('lastRun')}</span>

            <span className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.switch, COLUMN_HEADER_TEXT_CLASS_NAME)}>On</span>

            <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const DeploymentListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading deployments"
        className={twMerge(
            LIST_CONTAINER_CLASS_NAME,
            'flex w-full flex-col gap-3 self-start px-4 3xl:mx-auto 3xl:w-4/5'
        )}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <DeploymentListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div
                    className={twMerge(
                        DEPLOYMENT_ROW_GRID_CLASS_NAME,
                        'min-h-12 border-b border-stroke-neutral-secondary py-2 last:border-b-0 @4xl/list2:py-0'
                    )}
                    key={index}
                >
                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.name, 'h-4 w-40')} />

                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.workflows, 'h-4 w-20')} />

                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.tags, 'h-5 w-12 rounded-full')} />

                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.version, 'h-5 w-10')} />

                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.lastRun, 'h-4 w-20')} />

                    <Skeleton className={twMerge(DEPLOYMENT_ROW_AREA_CLASS_NAMES.switch, 'h-5 w-9 rounded-full')} />

                    <span className={DEPLOYMENT_ROW_AREA_CLASS_NAMES.menu} />
                </div>
            ))}
        </div>
    </div>
);

export default ProjectDeployments2;
