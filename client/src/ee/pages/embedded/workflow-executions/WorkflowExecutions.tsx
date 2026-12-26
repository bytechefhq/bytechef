import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AnyWorkflowExecutionsTable from '@/ee/pages/embedded/workflow-executions/components/AnyWorkflowExecutionsTable';
import AutomationExecutionsTable from '@/ee/pages/embedded/workflow-executions/components/AutomationExecutionsTable';
import {AnyWorkflowExecutionRowI} from '@/ee/pages/embedded/workflow-executions/utils/anyWorkflowExecutions';
import {WorkflowExecutionsSource} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsSources';
import {WorkflowExecution as EmbeddedWorkflowExecution} from '@/ee/shared/middleware/embedded/workflow/execution';
import AutomationExecutionSheet from '@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet';
import FilterTitle from '@/shared/components/filters/FilterTitle';
import Footer from '@/shared/layout/Footer';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {WorkflowExecution as AutomationExecution} from '@/shared/middleware/automation/workflow/execution';
import {ActivityIcon, RefreshCwIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import EmbeddedWorkflowExecutionsEmptyState from './components/EmbeddedWorkflowExecutionsEmptyState';
import EmbeddedWorkflowExecutionsFilterFields from './components/EmbeddedWorkflowExecutionsFilterFields';
import EmbeddedWorkflowExecutionsTable from './components/EmbeddedWorkflowExecutionsTable';
import EmbeddedWorkflowExecutionSheet from './components/workflow-execution-sheet/WorkflowExecutionSheet';
import {useEmbeddedWorkflowExecutionsPage} from './hooks/useEmbeddedWorkflowExecutionsPage';

export const WorkflowExecutions = () => {
    const workflowExecutionsState = useEmbeddedWorkflowExecutionsPage();

    const {
        activeFilters,
        filterPageNumber,
        filterSource,
        handlePaginationClick,
        hasActiveFilter,
        initialLoadComplete,
        isFirstRun,
        refetchWorkflowExecutions,
        workflowExecutionPage,
        workflowExecutions,
        workflowExecutionsError,
        workflowExecutionsIsFetching,
        workflowExecutionsIsLoading,
    } = workflowExecutionsState;

    const refreshButton = (
        <Tooltip>
            <TooltipTrigger asChild>
                <Button
                    aria-label="Refresh workflow executions"
                    disabled={workflowExecutionsIsFetching}
                    icon={<RefreshCwIcon className={twMerge(workflowExecutionsIsFetching && 'animate-spin')} />}
                    onClick={() => refetchWorkflowExecutions()}
                    size="icon"
                    variant="ghost"
                />
            </TooltipTrigger>

            <TooltipContent>Refresh</TooltipContent>
        </Tooltip>
    );

    return (
        <LayoutContainer
            footer={
                workflowExecutionPage?.content &&
                workflowExecutionPage.content.length > 0 && (
                    <Footer centerTitle className="3xl:w-full" position="main">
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
                isFirstRun ? (
                    <Header centerTitle={true} position="main" right={refreshButton} title="Workflow Executions" />
                ) : (
                    <Header
                        className="3xl:w-full"
                        position="main"
                        right={refreshButton}
                        title={
                            workflowExecutions && workflowExecutions.length > 0 ? (
                                <FilterTitle filters={activeFilters} />
                            ) : (
                                ''
                            )
                        }
                    />
                )
            }
            leftSidebarBody={
                <div className="space-y-4 px-2">
                    <EmbeddedWorkflowExecutionsFilterFields workflowExecutions={workflowExecutionsState} />
                </div>
            }
            leftSidebarHeader={<Header position="sidebar" title="Workflow Executions" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[workflowExecutionsError]} loading={workflowExecutionsIsLoading}>
                {workflowExecutions && workflowExecutions.length > 0 ? (
                    filterSource === WorkflowExecutionsSource.Any ? (
                        <AnyWorkflowExecutionsTable data={workflowExecutions as AnyWorkflowExecutionRowI[]} />
                    ) : filterSource === WorkflowExecutionsSource.Automations ? (
                        <AutomationExecutionsTable data={workflowExecutions as AutomationExecution[]} />
                    ) : (
                        <EmbeddedWorkflowExecutionsTable
                            data={workflowExecutions as EmbeddedWorkflowExecution[]}
                            showConnectedUser
                        />
                    )
                ) : hasActiveFilter ? (
                    <EmptyList
                        icon={<ActivityIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="There are no executed workflows for the current criteria."
                        title="No Matching Executions"
                    />
                ) : (
                    <EmbeddedWorkflowExecutionsEmptyState />
                )}
            </PageLoader>

            <AutomationExecutionSheet embedded />

            <EmbeddedWorkflowExecutionSheet />
        </LayoutContainer>
    );
};
