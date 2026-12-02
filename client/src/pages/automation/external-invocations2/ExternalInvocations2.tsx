import {type ExternalInvocationsProps} from '@/pages/automation/external-invocations/ExternalInvocations';
import ExternalInvocationDetailsDialog from '@/pages/automation/external-invocations/components/ExternalInvocationDetailsDialog';
import ExternalInvocationsFilterFields from '@/pages/automation/external-invocations/components/ExternalInvocationsFilterFields';
import {serverLabel} from '@/pages/automation/external-invocations/components/ExternalInvocationsTable';
import {useExternalInvocations} from '@/pages/automation/external-invocations/hooks/useExternalInvocations';
import {
    EXTERNAL_INVOCATION_SOURCE_OPTIONS,
    EXTERNAL_INVOCATION_STATUS_OPTIONS,
} from '@/pages/automation/external-invocations/utils/externalInvocationFilterOptions';
import {
    type ExternalInvocationLogItemType,
    SOURCE_LABELS,
} from '@/pages/automation/external-invocations/utils/externalInvocationLabels';
import ListActiveFilterBadges, {type ListActiveFilterI} from '@/shared/components/list2/ListActiveFilterBadges';
import ListFooter from '@/shared/components/list2/ListFooter';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListPagination from '@/shared/components/list2/ListPagination';
import ListStatusChips, {type ListStatusChipOptionI} from '@/shared/components/list2/ListStatusChips';
import ListTable from '@/shared/components/list2/ListTable';
import ExecutionListError from '@/shared/components/workflow-executions2/ExecutionListError';
import ExecutionsRefreshButton from '@/shared/components/workflow-executions2/ExecutionsRefreshButton';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {PlatformType} from '@/shared/middleware/graphql';
import {useCallback, useMemo, useState} from 'react';

import ExternalInvocationListColumnHeader from './components/ExternalInvocationListColumnHeader';
import ExternalInvocationListRows from './components/ExternalInvocationListRows';
import ExternalInvocationListSkeleton from './components/ExternalInvocationListSkeleton';
import {getExternalInvocationListItems} from './components/externalInvocationListItems';
import useExternalInvocationListTable from './components/useExternalInvocationListTable';

const STATUS_CHIP_OPTIONS: ListStatusChipOptionI[] = [
    {label: 'All'},
    {label: 'Success', value: 'SUCCESS'},
    {label: 'Error', value: 'ERROR'},
    {label: 'Timeout', value: 'TIMEOUT'},
];

const findOptionLabel = (options: Array<{label: unknown; value: unknown}> | undefined, value?: string) =>
    String(options?.find((option) => String(option.value) === value)?.label ?? value);

const ExternalInvocations2 = ({
    a2aServerOptions,
    appOptions,
    environmentId,
    firstRunEmptyState,
    mcpServerOptions,
    onViewJob,
    type,
    workflowExecutionSheet,
    workspaceScope,
}: ExternalInvocationsProps) => {
    const [selectedExternalInvocationLog, setSelectedExternalInvocationLog] = useState<
        ExternalInvocationLogItemType | undefined
    >();

    const externalInvocationsState = useExternalInvocations({environmentId, type, workspaceScope});

    const {
        externalInvocationLogPage,
        externalInvocationLogs,
        externalInvocationLogsError,
        externalInvocationLogsIsFetching,
        externalInvocationLogsIsLoading,
        filterA2aServerId,
        filterAppId,
        filterEndDate,
        filterMcpServerId,
        filterPageNumber,
        filterSource,
        filterStartDate,
        filterStatus,
        handleA2aServerChange,
        handleAppChange,
        handleEndDateChange,
        handleMcpServerChange,
        handlePaginationClick,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        refetchExternalInvocations,
    } = externalInvocationsState;

    const a2aServerNames = useMemo(
        () =>
            Object.fromEntries((a2aServerOptions ?? []).map((option) => [String(option.value), String(option.label)])),
        [a2aServerOptions]
    );

    const mcpServerNames = useMemo(
        () =>
            Object.fromEntries((mcpServerOptions ?? []).map((option) => [String(option.value), String(option.label)])),
        [mcpServerOptions]
    );

    const showConnectedUser = type === PlatformType.Embedded;

    const showSource = EXTERNAL_INVOCATION_SOURCE_OPTIONS[type].length > 1;

    const handleResetFilters = () => {
        handleSourceChange(undefined);
        handleStatusChange(undefined);
        handleStartDateChange(undefined);
        handleEndDateChange(undefined);
    };

    const activeFilters: ListActiveFilterI[] = [
        filterSource && {
            id: 'source',
            label: `Source: ${findOptionLabel(EXTERNAL_INVOCATION_SOURCE_OPTIONS[type], filterSource)}`,
            onClear: () => handleSourceChange(undefined),
        },
        filterStatus && {
            id: 'status',
            label: `Status: ${findOptionLabel(EXTERNAL_INVOCATION_STATUS_OPTIONS, filterStatus)}`,
            onClear: () => handleStatusChange(undefined),
        },
        filterMcpServerId && {
            id: 'mcpServer',
            label: `MCP server: ${findOptionLabel(mcpServerOptions, filterMcpServerId)}`,
            onClear: () => handleMcpServerChange(undefined),
        },
        filterA2aServerId && {
            id: 'a2aServer',
            label: `A2A server: ${findOptionLabel(a2aServerOptions, filterA2aServerId)}`,
            onClear: () => handleA2aServerChange(undefined),
        },
        filterAppId && {
            id: 'app',
            label: `App: ${findOptionLabel(appOptions, filterAppId)}`,
            onClear: () => handleAppChange(undefined),
        },
        filterStartDate && {
            id: 'startDate',
            label: `Start date: ${filterStartDate.toLocaleDateString()}`,
            onClear: () => handleStartDateChange(undefined),
        },
        filterEndDate && {
            id: 'endDate',
            label: `End date: ${filterEndDate.toLocaleDateString()}`,
            onClear: () => handleEndDateChange(undefined),
        },
    ].filter((filter): filter is ListActiveFilterI => !!filter);

    const totalPages = externalInvocationLogPage?.totalPages || 0;

    const isFirstRun =
        !externalInvocationLogsIsLoading &&
        !externalInvocationLogsError &&
        activeFilters.length === 0 &&
        filterPageNumber === 0 &&
        externalInvocationLogs.length === 0;

    const getServerLabel = useCallback(
        (externalInvocationLog: ExternalInvocationLogItemType) => {
            const server = serverLabel(externalInvocationLog, mcpServerNames, a2aServerNames);

            if (!showSource) {
                return server;
            }

            const source = SOURCE_LABELS[externalInvocationLog.source] || externalInvocationLog.source;

            return server === '—' ? source : `${source} · ${server}`;
        },
        [a2aServerNames, mcpServerNames, showSource]
    );

    const externalInvocationListItems = useMemo(
        () =>
            getExternalInvocationListItems({
                externalInvocationLogs,
                getServerLabel,
                onShowDetails: setSelectedExternalInvocationLog,
                onViewJob,
            }),
        [externalInvocationLogs, getServerLabel, onViewJob]
    );

    const externalInvocationListTable = useExternalInvocationListTable({
        items: externalInvocationListItems,
        showConnectedUser,
    });

    const listContent = (
        <ListTable
            columnHeader={
                <ExternalInvocationListColumnHeader
                    showConnectedUser={showConnectedUser}
                    table={externalInvocationListTable}
                />
            }
            itemCount={externalInvocationLogs.length}
            label="External invocations"
            listSearchText=""
            onClearSearch={handleResetFilters}
            pluralLabel="external invocations"
            top={
                <div className="flex flex-wrap items-center gap-3">
                    <ListStatusChips
                        label="Invocation status"
                        onChange={(status) => handleStatusChange(status ? {label: status, value: status} : undefined)}
                        options={STATUS_CHIP_OPTIONS}
                        value={filterStatus}
                    />

                    <ListActiveFilterBadges
                        filters={activeFilters.filter((filter) => filter.id !== 'status')}
                        onResetFilters={handleResetFilters}
                    />
                </div>
            }
        >
            <ExternalInvocationListRows showConnectedUser={showConnectedUser} table={externalInvocationListTable} />
        </ListTable>
    );

    let content = listContent;

    if (externalInvocationLogsError) {
        content = (
            <ExecutionListError
                message="External invocations could not be loaded."
                onRetry={() => refetchExternalInvocations()}
            />
        );
    } else if (externalInvocationLogsIsLoading) {
        content = <ExternalInvocationListSkeleton showConnectedUser={showConnectedUser} />;
    } else if (isFirstRun) {
        content = <>{firstRunEmptyState}</>;
    }

    const footer = content === listContent && totalPages > 0 && (
        <ListFooter>
            <ListPagination
                label="External invocation pages"
                onNextPage={() => handlePaginationClick(filterPageNumber + 1)}
                onPreviousPage={() => handlePaginationClick(filterPageNumber - 1)}
                page={filterPageNumber}
                pageSize={externalInvocationLogPage?.size}
                totalElements={externalInvocationLogPage?.totalElements}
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
                                    fetching={externalInvocationLogsIsFetching}
                                    label="Refresh external invocations"
                                    onRefresh={() => refetchExternalInvocations()}
                                />
                            </div>
                        )
                    }
                    title={
                        <ListPageTitle
                            count={externalInvocationLogPage?.totalElements}
                            plural="external invocations"
                            singular="external invocation"
                            title="External Invocations"
                        />
                    }
                />
            }
            leftSidebarBody={
                <div className="space-y-4 px-2">
                    <ExternalInvocationsFilterFields
                        a2aServerOptions={a2aServerOptions}
                        appOptions={appOptions}
                        externalInvocations={externalInvocationsState}
                        mcpServerOptions={mcpServerOptions}
                        type={type}
                    />
                </div>
            }
            leftSidebarHeader={<Header position="sidebar" title="External Invocations" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            {content}

            {selectedExternalInvocationLog && (
                <ExternalInvocationDetailsDialog
                    externalInvocationLog={selectedExternalInvocationLog}
                    onClose={() => setSelectedExternalInvocationLog(undefined)}
                />
            )}

            {workflowExecutionSheet}
        </LayoutContainer>
    );
};

export default ExternalInvocations2;
