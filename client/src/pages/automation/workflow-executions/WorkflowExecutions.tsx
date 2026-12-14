import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useWorkflowExecutions} from '@/pages/automation/workflow-executions/hooks/useWorkflowExecutions';
import {getWorkflowExecutionsFilters} from '@/pages/automation/workflow-executions/utils/workflowExecutionsFilters';
import {
    getWorkflowExecutionsSourceDeploymentHeader,
    getWorkflowExecutionsSources,
} from '@/pages/automation/workflow-executions/utils/workflowExecutionsSources';
import FilterTitle from '@/shared/components/filters/FilterTitle';
import useEeEdition from '@/shared/edition/useEeEdition';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Footer from '@/shared/layout/Footer';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {GetWorkflowExecutionsPageSourceEnum} from '@/shared/middleware/automation/workflow/execution';
import {ActivityIcon, RefreshCwIcon} from 'lucide-react';
import {useMemo} from 'react';
import {twMerge} from 'tailwind-merge';

import WorkflowExecutionsEmptyState from './components/WorkflowExecutionsEmptyState';
import WorkflowExecutionsFilterFields from './components/WorkflowExecutionsFilterFields';
import WorkflowExecutionsTable from './components/WorkflowExecutionsTable';
import WorkflowExecutionSheet from './components/workflow-execution-sheet/WorkflowExecutionSheet';

export const WorkflowExecutions = () => {
    const workflowExecutionsState = useWorkflowExecutions();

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
        handlePaginationClick,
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

    const eeEdition = useEeEdition();

    const initialLoadComplete = useInitialLoadComplete(workflowExecutionsIsLoading);

    const deploymentHeader = getWorkflowExecutionsSourceDeploymentHeader(filterSource);

    const sources = useMemo(() => getWorkflowExecutionsSources(eeEdition), [eeEdition]);

    const activeFilters = useMemo(
        () =>
            getWorkflowExecutionsFilters({
                endDate: filterEndDate,
                projectDeploymentId: filterProjectDeploymentId,
                projectDeployments,
                projectId: filterProjectId,
                projects,
                startDate: filterStartDate,
                status: filterStatus,
                workflowId: filterWorkflowId,
                workflows,
            }),
        [
            filterEndDate,
            filterProjectDeploymentId,
            filterProjectId,
            filterStartDate,
            filterStatus,
            filterWorkflowId,
            projectDeployments,
            projects,
            workflows,
        ]
    );

    // An empty page of a non-empty result, e.g. a bookmarked page number after older executions were purged.
    const isPastLastPage = !!workflowExecutionPage?.totalElements;

    const isFirstRun = !hasActiveFilters && !isPastLastPage && workflowExecutions?.length === 0;

    let emptyState = <WorkflowExecutionsEmptyState onRefresh={() => refetchWorkflowExecutions()} />;

    if (isPastLastPage) {
        emptyState = (
            <EmptyList
                button={<Button label="Go to first page" onClick={() => handlePaginationClick(0)} variant="outline" />}
                icon={<ActivityIcon className="size-24 text-stroke-neutral-tertiary" />}
                message="This page is past the last execution."
                title="No Executions on This Page"
            />
        );
    } else if (hasActiveFilters) {
        emptyState = (
            <EmptyFilterResult entityName="executions" entityTitle="Executions" onClear={handleClearFilters} />
        );
    }

    return (
        <LayoutContainer
            footer={
                workflowExecutionPage?.content &&
                workflowExecutionPage.content.length > 0 && (
                    <Footer centerTitle className="border-t border-stroke-neutral-primary 3xl:w-full" position="main">
                        <TablePagination
                            onClick={handlePaginationClick}
                            pageNumber={filterPageNumber ? filterPageNumber : 0}
                            pageSize={workflowExecutionPage.size!}
                            totalElements={workflowExecutionPage.totalElements!}
                            totalPages={workflowExecutionPage.totalPages!}
                        />
                    </Footer>
                )
            }
            header={
                <Header
                    className="3xl:w-full"
                    position="main"
                    right={
                        <div className="flex items-center gap-2">
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Refresh workflow executions"
                                        disabled={workflowExecutionsIsFetching}
                                        icon={
                                            <RefreshCwIcon
                                                className={twMerge(workflowExecutionsIsFetching && 'animate-spin')}
                                            />
                                        }
                                        onClick={() => refetchWorkflowExecutions()}
                                        size="icon"
                                        variant="outline"
                                    />
                                </TooltipTrigger>

                                <TooltipContent>Refresh</TooltipContent>
                            </Tooltip>
                        </div>
                    }
                    title={
                        workflowExecutionPage?.content && workflowExecutionPage.content.length > 0 ? (
                            <FilterTitle filters={activeFilters} />
                        ) : (
                            isFirstRun && 'Workflow Executions'
                        )
                    }
                />
            }
            leftSidebarBody={
                <div className="space-y-4 px-2">
                    <WorkflowExecutionsFilterFields sources={sources} workflowExecutions={workflowExecutionsState} />
                </div>
            }
            leftSidebarHeader={<Header position="sidebar" title="Workflow Executions" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[workflowExecutionsError]} loading={workflowExecutionsIsLoading}>
                {workflowExecutions && workflowExecutions.length > 0 ? (
                    <WorkflowExecutionsTable
                        deploymentHeader={deploymentHeader}
                        showSourceIcon={filterSource === GetWorkflowExecutionsPageSourceEnum.Any}
                        workflowExecutions={workflowExecutions}
                    />
                ) : (
                    emptyState
                )}
            </PageLoader>

            <WorkflowExecutionSheet />
        </LayoutContainer>
    );
};
