import Button from '@/components/Button/Button';
import {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import TablePagination from '@/components/TablePagination';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ExternalInvocationDetailsDialog from '@/pages/automation/external-invocations/components/ExternalInvocationDetailsDialog';
import ExternalInvocationsFilterFields from '@/pages/automation/external-invocations/components/ExternalInvocationsFilterFields';
import ExternalInvocationsTable from '@/pages/automation/external-invocations/components/ExternalInvocationsTable';
import {
    ExternalInvocationsWorkspaceScopeI,
    useExternalInvocations,
} from '@/pages/automation/external-invocations/hooks/useExternalInvocations';
import {EXTERNAL_INVOCATION_SOURCE_OPTIONS} from '@/pages/automation/external-invocations/utils/externalInvocationFilterOptions';
import {type ExternalInvocationLogItemType} from '@/pages/automation/external-invocations/utils/externalInvocationLabels';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import Footer from '@/shared/layout/Footer';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {PlatformType} from '@/shared/middleware/graphql';
import {HammerIcon, RefreshCwIcon} from 'lucide-react';
import {ReactNode, useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

export interface ExternalInvocationsProps {
    a2aServerOptions?: Array<ComboBoxItemType>;
    appOptions?: Array<ComboBoxItemType>;
    environmentId?: number;
    /* Shown instead of the filters and the table when nothing has been recorded yet and no filter is set. */
    firstRunEmptyState: ReactNode;
    mcpServerOptions?: Array<ComboBoxItemType>;
    onViewJob?: (jobId: number) => void;
    type: PlatformType;
    workflowExecutionSheet?: ReactNode;
    workspaceScope?: ExternalInvocationsWorkspaceScopeI;
}

export const ExternalInvocations = ({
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
        handlePaginationClick,
        refetchExternalInvocations,
    } = externalInvocationsState;

    const initialLoadComplete = useInitialLoadComplete(externalInvocationLogsIsLoading);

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

    const showSource = EXTERNAL_INVOCATION_SOURCE_OPTIONS[type].length > 1;

    const hasActiveFilters =
        !!filterA2aServerId ||
        !!filterAppId ||
        !!filterEndDate ||
        !!filterMcpServerId ||
        !!filterStatus ||
        !!filterStartDate ||
        !!filterSource;

    const isFirstRun =
        !externalInvocationLogsIsLoading &&
        !externalInvocationLogsError &&
        !hasActiveFilters &&
        filterPageNumber === 0 &&
        externalInvocationLogs.length === 0;

    return (
        <LayoutContainer
            footer={
                externalInvocationLogPage?.content &&
                externalInvocationLogPage.content.length > 0 && (
                    <Footer centerTitle className="border-t border-stroke-neutral-primary 3xl:w-full" position="main">
                        <TablePagination
                            onClick={handlePaginationClick}
                            pageNumber={filterPageNumber}
                            pageSize={externalInvocationLogPage.size}
                            totalElements={externalInvocationLogPage.totalElements}
                            totalPages={externalInvocationLogPage.totalPages}
                        />
                    </Footer>
                )
            }
            header={
                <Header
                    className="3xl:w-full"
                    position="main"
                    right={
                        <div className="flex items-center gap-1">
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Refresh external invocations"
                                        disabled={externalInvocationLogsIsFetching}
                                        icon={
                                            <RefreshCwIcon
                                                className={twMerge(externalInvocationLogsIsFetching && 'animate-spin')}
                                            />
                                        }
                                        onClick={() => refetchExternalInvocations()}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </TooltipTrigger>

                                <TooltipContent>Refresh</TooltipContent>
                            </Tooltip>
                        </div>
                    }
                    title="External Invocations"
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
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[externalInvocationLogsError]} loading={externalInvocationLogsIsLoading}>
                {externalInvocationLogs.length > 0 ? (
                    <div className="w-full self-start p-4 pt-0">
                        <ExternalInvocationsTable
                            a2aServerNames={a2aServerNames}
                            externalInvocationLogs={externalInvocationLogs}
                            mcpServerNames={mcpServerNames}
                            onSelect={setSelectedExternalInvocationLog}
                            onViewJob={onViewJob}
                            showConnectedUser={type === PlatformType.Embedded}
                            showSource={showSource}
                        />
                    </div>
                ) : isFirstRun ? (
                    firstRunEmptyState
                ) : (
                    <EmptyList
                        icon={<HammerIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="No external invocations match the current filter."
                        title="No Matching External Invocations"
                    />
                )}
            </PageLoader>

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
