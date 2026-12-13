import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {A2A_SERVER_STEPS} from '@/pages/automation/a2a-servers/A2aServers';
import A2aServerDialog from '@/pages/automation/a2a-servers/components/A2aServerDialog';
import A2aServersLeftSidebarNav from '@/pages/automation/a2a-servers/components/A2aServersLeftSidebarNav';
import useA2aServers, {A2aServersFilterType} from '@/pages/automation/a2a-servers/hooks/useA2aServers';
import {A2A_SERVERS_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import ProjectDeploymentWorkflowExecutionsSheet from '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet';
import ServerList from '@/pages/automation/servers2/components/ServerList';
import ServerListSkeleton from '@/pages/automation/servers2/components/ServerListSkeleton';
import ServerListToolbar from '@/pages/automation/servers2/components/ServerListToolbar';
import useServerList from '@/pages/automation/servers2/hooks/useServerList';
import {
    type ServerListEntryI,
    type ServerStatusFilterType,
    needsAttention,
} from '@/pages/automation/servers2/utils/serverStatus';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {A2aServer} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {FilterXIcon, NetworkIcon} from 'lucide-react';
import {useMemo} from 'react';

import A2aServerRow2 from './components/A2aServerRow2';
import useA2aServerSkillCounts from './hooks/useA2aServerSkillCounts';

const EMPTY_STATUS_MESSAGES: Record<ServerStatusFilterType, string> = {
    all: 'No A2A servers.',
    attention: 'Every enabled A2A server has skills.',
    disabled: 'No A2A server is disabled.',
    enabled: 'No A2A server is enabled.',
};

interface A2aServerEntryI extends ServerListEntryI {
    a2aServer: A2aServer;
}

const A2aServers2 = () => {
    const {
        a2aProjectsIsLoading,
        a2aServersError,
        a2aServersIsLoading,
        filterData,
        filteredA2aServers,
        tags,
        tagsError,
        tagsIsLoading,
        uniqueProjects,
    } = useA2aServers();

    const a2aServers = filteredA2aServers as A2aServer[];

    const skillCounts = useA2aServerSkillCounts(a2aServers.map((a2aServer) => a2aServer.id));

    const serverEntries = useMemo(
        () =>
            a2aServers.map((a2aServer): A2aServerEntryI => ({
                a2aServer,
                enabled: a2aServer.enabled,
                id: a2aServer.id,
                lastModifiedDate: a2aServer.lastModifiedDate,
                name: a2aServer.name,
                toolCount: skillCounts.get(a2aServer.id),
            })),
        [a2aServers, skillCounts]
    );

    const {
        handleClearListFilters,
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        handleStatusFilterChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        statusCounts,
        statusFilter,
        visibleServers,
    } = useServerList(serverEntries);

    const workflowReadOnlyValue = useMemo(() => ({useGetComponentDefinitionsQuery}), []);

    const hasSidebarFilter = !!filterData.id;
    const listIsLoading = a2aServersIsLoading || tagsIsLoading;
    const isFirstRun = !listIsLoading && !a2aServersError && !hasSidebarFilter && a2aServers.length === 0;
    const showList = !listIsLoading && a2aServers.length > 0;

    const visibleA2aServerIds = useMemo(
        () => (listIsLoading ? undefined : visibleServers.map((visibleServer) => visibleServer.id)),
        [listIsLoading, visibleServers]
    );

    const {arrivedId: arrivedA2aServerId} = useListArrival({
        itemIds: visibleA2aServerIds,
        itemName: 'A2A server',
        paramName: 'a2aServerId',
    });

    const pageTitle = useMemo(() => {
        if (filterData.id && filterData.type === A2aServersFilterType.Project) {
            return uniqueProjects.find((project) => project.id === filterData.id)?.name ?? 'Project';
        }

        if (filterData.id && filterData.type === A2aServersFilterType.Tag) {
            const tagName = tags?.find((tag) => tag.id === filterData.id)?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All A2A servers';
    }, [filterData.id, filterData.type, tags, uniqueProjects]);

    return (
        <LayoutContainer
            header={
                listIsLoading ? (
                    <ListHeaderSkeleton />
                ) : isFirstRun ? (
                    <Header centerTitle position="main" title="A2A Servers" />
                ) : (
                    <Header
                        centerTitle={true}
                        position="main"
                        right={
                            <div className="flex items-center gap-2">
                                {showList && (
                                    <ServerListToolbar
                                        onSearchTextChange={handleSearchTextChange}
                                        onSortChange={handleSortChange}
                                        onStatusFilterChange={handleStatusFilterChange}
                                        searchInputRef={searchInputRef}
                                        searchLabel="Search A2A servers"
                                        searchText={searchText}
                                        sort={sort}
                                        statusCounts={statusCounts}
                                        statusFilter={statusFilter}
                                        toolsLabel="Skills"
                                    />
                                )}

                                <A2aServerDialog triggerNode={<Button label="New A2A Server" />} />
                            </div>
                        }
                        title={
                            <h1 className="flex items-baseline gap-2">
                                <span className="truncate font-semibold">{pageTitle}</span>

                                <span
                                    aria-label={`${a2aServers.length} ${a2aServers.length === 1 ? 'A2A server' : 'A2A servers'}`}
                                    className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                >
                                    {a2aServers.length}
                                </span>
                            </h1>
                        }
                    />
                )
            }
            leftSidebarBody={
                <A2aServersLeftSidebarNav
                    a2aProjectsIsLoading={a2aProjectsIsLoading}
                    filterData={filterData}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                    uniqueProjects={uniqueProjects}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="A2A Servers" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[a2aServersError, tagsError]} loading={false}>
                {listIsLoading ? (
                    <ServerListSkeleton label="Loading A2A servers" toolsLabel="Skills" />
                ) : showList ? (
                    <WorkflowReadOnlyProvider value={workflowReadOnlyValue}>
                        <ServerList
                            emptyStatusMessages={EMPTY_STATUS_MESSAGES}
                            listLabel="A2A servers"
                            listSearchText={listSearchText}
                            onClearListFilters={handleClearListFilters}
                            onColumnSortClick={handleColumnSortClick}
                            renderServer={(serverEntry: A2aServerEntryI) => (
                                <A2aServerRow2
                                    a2aServer={serverEntry.a2aServer}
                                    arrived={serverEntry.id === arrivedA2aServerId}
                                    key={serverEntry.id}
                                    needsAttention={needsAttention(serverEntry)}
                                    skillCount={serverEntry.toolCount}
                                    tags={tags}
                                />
                            )}
                            servers={visibleServers}
                            sort={sort}
                            statusFilter={statusFilter}
                            toolsLabel="Skills"
                        />

                        <ProjectDeploymentWorkflowExecutionsSheet />
                    </WorkflowReadOnlyProvider>
                ) : hasSidebarFilter ? (
                    <EmptyState
                        description="Try a different filter."
                        icon={<FilterXIcon />}
                        title="No matching A2A servers"
                    />
                ) : (
                    <EmptyState
                        actions={<A2aServerDialog triggerNode={<Button label="Create A2A Server" />} />}
                        description="An A2A server publishes an agent that other agents can discover and hand tasks to, over the Agent2Agent protocol. Each workflow you add becomes one of its skills."
                        docsLink={{href: A2A_SERVERS_DOCUMENTATION_URL, label: 'How A2A servers work'}}
                        icon={<NetworkIcon />}
                        title="Create your first A2A server"
                    >
                        <JourneySteps aria-label="Getting started" steps={A2A_SERVER_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default A2aServers2;
