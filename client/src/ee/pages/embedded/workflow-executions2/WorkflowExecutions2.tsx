import EmbeddedWorkflowExecutionsEmptyState from '@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionsEmptyState';
import EmbeddedWorkflowExecutionsFilterFields from '@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionsFilterFields';
import EmbeddedWorkflowExecutionSheet from '@/ee/pages/embedded/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet';
import {useEmbeddedWorkflowExecutionsPage} from '@/ee/pages/embedded/workflow-executions/hooks/useEmbeddedWorkflowExecutionsPage';
import {WorkflowExecutionsSource} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsSources';
import AutomationExecutionSheet from '@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet';
import ListActiveFilterBadges, {type ListActiveFilterI} from '@/shared/components/list2/ListActiveFilterBadges';
import ListFooter from '@/shared/components/list2/ListFooter';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListPagination from '@/shared/components/list2/ListPagination';
import ListStatusChips from '@/shared/components/list2/ListStatusChips';
import ListTable from '@/shared/components/list2/ListTable';
import ExecutionListColumnHeader from '@/shared/components/workflow-executions2/ExecutionListColumnHeader';
import ExecutionListError from '@/shared/components/workflow-executions2/ExecutionListError';
import ExecutionListRows from '@/shared/components/workflow-executions2/ExecutionListRows';
import ExecutionListSkeleton from '@/shared/components/workflow-executions2/ExecutionListSkeleton';
import ExecutionsRefreshButton from '@/shared/components/workflow-executions2/ExecutionsRefreshButton';
import {EXECUTION_STATUS_CHIP_OPTIONS} from '@/shared/components/workflow-executions2/executionStatusChipOptions';
import useExecutionListTable from '@/shared/components/workflow-executions2/useExecutionListTable';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useMemo} from 'react';

import {
    type EmbeddedExecutionRowType,
    getEmbeddedExecutionColumnLabels,
    useEmbeddedExecutionListItems,
} from './components/embeddedExecutionListItems';

const WORKFLOW_EXECUTIONS2_PATH = '/embedded/workflow-executions2';

const WorkflowExecutions2 = () => {
    const workflowExecutionsState = useEmbeddedWorkflowExecutionsPage(WORKFLOW_EXECUTIONS2_PATH);

    const {
        activeFilters,
        filterPageNumber,
        filterSource,
        filterStatus,
        handleClearFilters,
        handleConnectedUserChange,
        handleEndDateChange,
        handleIntegrationChange,
        handleIntegrationInstanceConfigurationChange,
        handlePaginationClick,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        handleWorkflowChange,
        isFirstRun,
        refetchWorkflowExecutions,
        workflowExecutionPage,
        workflowExecutions,
        workflowExecutionsError,
        workflowExecutionsIsFetching,
        workflowExecutionsIsLoading,
    } = workflowExecutionsState;

    const filterBadges = useMemo(() => {
        const clearHandlers: Record<string, () => void> = {
            'Connected User': () => handleConnectedUserChange(undefined),
            'End date': () => handleEndDateChange(undefined),
            'Instance Configuration': () => handleIntegrationInstanceConfigurationChange(undefined),
            Integration: () => handleIntegrationChange(undefined),
            Source: () => handleSourceChange(WorkflowExecutionsSource.Any),
            'Start date': () => handleStartDateChange(undefined),
            Status: () => handleStatusChange(undefined),
            Workflow: () => handleWorkflowChange(undefined),
        };

        return activeFilters
            .filter(
                (filter) =>
                    !!filter.value &&
                    !!clearHandlers[filter.label] &&
                    (filter.label !== 'Source' || filterSource !== WorkflowExecutionsSource.Any)
            )
            .map((filter): ListActiveFilterI => ({
                id: filter.label,
                label: `${filter.label}: ${filter.value}`,
                onClear: clearHandlers[filter.label],
            }));
    }, [
        activeFilters,
        handleConnectedUserChange,
        handleEndDateChange,
        handleIntegrationChange,
        handleIntegrationInstanceConfigurationChange,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        filterSource,
        handleWorkflowChange,
    ]);

    const columnLabels = getEmbeddedExecutionColumnLabels(filterSource);

    const executionListItems = useEmbeddedExecutionListItems({
        executions: (workflowExecutions || []) as EmbeddedExecutionRowType[],
        source: filterSource,
    });

    const executionListTable = useExecutionListTable({...columnLabels, items: executionListItems});

    const page = filterPageNumber || 0;
    const totalPages = workflowExecutionPage?.totalPages || 0;

    const listContent = (
        <ListTable
            columnHeader={<ExecutionListColumnHeader table={executionListTable} />}
            itemCount={workflowExecutions?.length || 0}
            label="Executions"
            listSearchText=""
            onClearSearch={handleClearFilters}
            pluralLabel="executions"
            top={
                <div className="flex flex-wrap items-center gap-3">
                    <ListStatusChips
                        label="Execution status"
                        onChange={(status) => handleStatusChange(status ? {label: status, value: status} : undefined)}
                        options={EXECUTION_STATUS_CHIP_OPTIONS}
                        value={filterStatus}
                    />

                    <ListActiveFilterBadges
                        filters={filterBadges.filter((filter) => filter.id !== 'Status')}
                        onResetFilters={handleClearFilters}
                    />
                </div>
            }
        >
            <ExecutionListRows table={executionListTable} />
        </ListTable>
    );

    let content = listContent;

    if (workflowExecutionsError) {
        content = (
            <ExecutionListError message="Executions could not be loaded." onRetry={() => refetchWorkflowExecutions()} />
        );
    } else if (workflowExecutionsIsLoading) {
        content = <ExecutionListSkeleton {...columnLabels} />;
    } else if (isFirstRun) {
        content = <EmbeddedWorkflowExecutionsEmptyState />;
    }

    const footer = content === listContent && totalPages > 0 && (
        <ListFooter>
            <ListPagination
                label="Execution pages"
                onNextPage={() => handlePaginationClick(page + 1)}
                onPreviousPage={() => handlePaginationClick(page - 1)}
                page={page}
                pageSize={workflowExecutionPage?.size}
                totalElements={workflowExecutionPage?.totalElements}
                totalPages={totalPages}
            />
        </ListFooter>
    );

    return (
        <LayoutContainer
            footer={footer}
            header={
                <Header
                    centerTitle
                    position="main"
                    right={
                        !isFirstRun && (
                            <div className="flex items-center gap-2">
                                <ExecutionsRefreshButton
                                    fetching={workflowExecutionsIsFetching}
                                    label="Refresh executions"
                                    onRefresh={() => refetchWorkflowExecutions()}
                                />
                            </div>
                        )
                    }
                    title={
                        <ListPageTitle
                            count={workflowExecutionPage?.totalElements}
                            plural="executions"
                            singular="execution"
                            title="Executions"
                        />
                    }
                />
            }
            leftSidebarBody={
                <div className="space-y-4 px-2">
                    <EmbeddedWorkflowExecutionsFilterFields workflowExecutions={workflowExecutionsState} />
                </div>
            }
            leftSidebarHeader={<Header position="sidebar" title="Executions" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            {content}

            <AutomationExecutionSheet />

            <EmbeddedWorkflowExecutionSheet />
        </LayoutContainer>
    );
};

export default WorkflowExecutions2;
