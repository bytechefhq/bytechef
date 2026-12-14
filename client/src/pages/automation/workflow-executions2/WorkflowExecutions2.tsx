import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import WorkflowExecutionsEmptyState from '@/pages/automation/workflow-executions/components/WorkflowExecutionsEmptyState';
import WorkflowExecutionsFilterFields from '@/pages/automation/workflow-executions/components/WorkflowExecutionsFilterFields';
import WorkflowExecutionSheet from '@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet';
import {useWorkflowExecutions} from '@/pages/automation/workflow-executions/hooks/useWorkflowExecutions';
import {useWorkflowExecutionsTable} from '@/pages/automation/workflow-executions/hooks/useWorkflowExecutionsTable';
import {getWorkflowExecutionsFilters} from '@/pages/automation/workflow-executions/utils/workflowExecutionsFilters';
import {
    DEFAULT_WORKFLOW_EXECUTIONS_SOURCE,
    getWorkflowExecutionsSourceDeploymentHeader,
    getWorkflowExecutionsSources,
} from '@/pages/automation/workflow-executions/utils/workflowExecutionsSources';
import ListActiveFilterBadges, {type ListActiveFilterI} from '@/shared/components/list2/ListActiveFilterBadges';
import ListFiltersPopover from '@/shared/components/list2/ListFiltersPopover';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListPagination from '@/shared/components/list2/ListPagination';
import ListStatusChips from '@/shared/components/list2/ListStatusChips';
import ListTable from '@/shared/components/list2/ListTable';
import ExecutionListColumnHeader from '@/shared/components/workflow-executions2/ExecutionListColumnHeader';
import ExecutionListError from '@/shared/components/workflow-executions2/ExecutionListError';
import ExecutionListSkeleton from '@/shared/components/workflow-executions2/ExecutionListSkeleton';
import ExecutionsRefreshButton from '@/shared/components/workflow-executions2/ExecutionsRefreshButton';
import {EXECUTION_STATUS_CHIP_OPTIONS} from '@/shared/components/workflow-executions2/executionStatusChipOptions';
import useEeEdition from '@/shared/edition/useEeEdition';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {GetWorkflowExecutionsPageSourceEnum} from '@/shared/middleware/automation/workflow/execution';
import {ActivityIcon} from 'lucide-react';
import {useMemo} from 'react';

import AutomationExecutionRows2 from './components/AutomationExecutionRows2';

const WORKFLOW_EXECUTIONS2_PATH = '/automation/workflow-executions2';

const WorkflowExecutions2 = () => {
    const workflowExecutionsState = useWorkflowExecutions(WORKFLOW_EXECUTIONS2_PATH);

    const {
        filterEndDate,
        filterPageNumber,
        filterProjectDeploymentId,
        filterProjectId,
        filterSource,
        filterStartDate,
        filterStatus,
        filterWorkflowId,
        handleClearFilters,
        handleEndDateChange,
        handlePaginationClick,
        handleProjectChange,
        handleProjectDeploymentChange,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        handleWorkflowChange,
        hasActiveFilters,
        projectDeployments,
        projects,
        refetchWorkflowExecutions,
        workflowExecutionPage,
        workflowExecutions,
        workflowExecutionsError,
        workflowExecutionsIsFetching,
        workflowExecutionsIsLoading,
        workflows,
    } = workflowExecutionsState;

    const {expandedJobIds, handleRowClick, handleToggleExpand} = useWorkflowExecutionsTable();

    const eeEdition = useEeEdition();

    const sources = useMemo(() => getWorkflowExecutionsSources(eeEdition), [eeEdition]);

    const showSource = filterSource === GetWorkflowExecutionsPageSourceEnum.Any;

    const activeFilters = useMemo(() => {
        const clearHandlers: Record<string, () => void> = {
            Deployment: () => handleProjectDeploymentChange(undefined),
            'End date': () => handleEndDateChange(undefined),
            Project: () => handleProjectChange(undefined),
            'Start date': () => handleStartDateChange(undefined),
            Status: () => handleStatusChange(undefined),
            Workflow: () => handleWorkflowChange(undefined),
        };

        const filterBadges: ListActiveFilterI[] = getWorkflowExecutionsFilters({
            endDate: filterEndDate,
            projectDeploymentId: filterProjectDeploymentId,
            projectDeployments,
            projectId: filterProjectId,
            projects,
            startDate: filterStartDate,
            status: filterStatus,
            workflowId: filterWorkflowId,
            workflows,
        })
            .filter((filter) => !!filter.value)
            .map((filter) => ({
                id: filter.label,
                label: `${filter.label}: ${filter.value}`,
                onClear: clearHandlers[filter.label],
            }));

        if (filterSource !== DEFAULT_WORKFLOW_EXECUTIONS_SOURCE) {
            const sourceLabel = sources.find((source) => source.value === filterSource)?.label;

            filterBadges.unshift({
                id: 'Source',
                label: `Source: ${sourceLabel || filterSource}`,
                onClear: () => handleSourceChange(DEFAULT_WORKFLOW_EXECUTIONS_SOURCE),
            });
        }

        return filterBadges;
    }, [
        filterEndDate,
        filterProjectDeploymentId,
        filterProjectId,
        filterSource,
        filterStartDate,
        filterStatus,
        filterWorkflowId,
        handleEndDateChange,
        handleProjectChange,
        handleProjectDeploymentChange,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        handleWorkflowChange,
        projectDeployments,
        projects,
        sources,
        workflows,
    ]);

    const columnLabels = {
        contextLabel: 'Project',
        detailLabel: showSource ? 'Source' : getWorkflowExecutionsSourceDeploymentHeader(filterSource),
    };

    const page = filterPageNumber || 0;
    const totalPages = workflowExecutionPage?.totalPages || 0;

    const isPastLastPage = !!workflowExecutionPage?.totalElements && !workflowExecutions?.length;

    const isFirstRun = !!workflowExecutionPage && !hasActiveFilters && !workflowExecutionPage.totalElements;

    let content = (
        <ListTable
            columnHeader={<ExecutionListColumnHeader {...columnLabels} />}
            footer={
                totalPages > 1 && (
                    <ListPagination
                        label="Execution pages"
                        onNextPage={() => handlePaginationClick(page + 1)}
                        onPreviousPage={() => handlePaginationClick(page - 1)}
                        page={page}
                        totalPages={totalPages}
                    />
                )
            }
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
                        filters={activeFilters.filter((filter) => filter.id !== 'Status')}
                        onResetFilters={handleClearFilters}
                    />
                </div>
            }
        >
            <AutomationExecutionRows2
                executions={workflowExecutions || []}
                expandedJobIds={expandedJobIds}
                onSelect={handleRowClick}
                onToggleExpand={handleToggleExpand}
                showSource={showSource}
            />
        </ListTable>
    );

    if (workflowExecutionsError) {
        content = (
            <ExecutionListError message="Executions could not be loaded." onRetry={() => refetchWorkflowExecutions()} />
        );
    } else if (workflowExecutionsIsLoading) {
        content = <ExecutionListSkeleton {...columnLabels} />;
    } else if (isFirstRun) {
        content = <WorkflowExecutionsEmptyState onRefresh={() => refetchWorkflowExecutions()} />;
    } else if (isPastLastPage) {
        content = (
            <EmptyList
                button={<Button label="Go to first page" onClick={() => handlePaginationClick(0)} variant="outline" />}
                icon={<ActivityIcon className="size-24 text-stroke-neutral-tertiary" />}
                message="This page is past the last execution."
                title="No Executions on This Page"
            />
        );
    }

    return (
        <LayoutContainer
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

                                <ListFiltersPopover
                                    activeFilterCount={activeFilters.length}
                                    label="Execution filters"
                                    onResetFilters={handleClearFilters}
                                >
                                    <WorkflowExecutionsFilterFields
                                        sources={sources}
                                        workflowExecutions={workflowExecutionsState}
                                    />
                                </ListFiltersPopover>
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
            leftSidebarOpen={false}
        >
            {content}

            <WorkflowExecutionSheet />
        </LayoutContainer>
    );
};

export default WorkflowExecutions2;
