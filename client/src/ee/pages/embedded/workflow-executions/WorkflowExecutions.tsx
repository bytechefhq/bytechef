import Button from '@/components/Button/Button';
import ComboBox, {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import DatePicker from '@/components/DatePicker/DatePicker';
import EmptyList from '@/components/EmptyList';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import TablePagination from '@/components/TablePagination';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Label} from '@/components/ui/label';
import {EMBEDDED_WORKFLOW_EXECUTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import AnyWorkflowExecutionsTable from '@/ee/pages/embedded/workflow-executions/components/AnyWorkflowExecutionsTable';
import AutomationExecutionsTable from '@/ee/pages/embedded/workflow-executions/components/AutomationExecutionsTable';
import {useWorkflowExecutions} from '@/ee/pages/embedded/workflow-executions/hooks/useWorkflowExecutions';
import useEmbeddedWorkflowExecutionSheetStore from '@/ee/pages/embedded/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {
    AnyWorkflowExecutionRowI,
    toAnyWorkflowExecutionRow,
} from '@/ee/pages/embedded/workflow-executions/utils/anyWorkflowExecutions';
import {
    getIntegrationInstanceConfigurationIntegrationName,
    getWorkflowExecutionsFilters,
} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsFilters';
import {
    WORKFLOW_EXECUTIONS_SOURCE_OPTIONS,
    WorkflowExecutionsSource,
    WorkflowExecutionsSourceType,
    getWorkflowExecutionsSource,
} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsSources';
import {Integration, IntegrationStatus} from '@/ee/shared/middleware/embedded/configuration';
import {ConnectedUser} from '@/ee/shared/middleware/embedded/connected-user';
import {
    GetWorkflowExecutionsPageJobStatusEnum,
    WorkflowExecution as EmbeddedWorkflowExecution,
    WorkflowExecutionFromJSON as EmbeddedWorkflowExecutionFromJSON,
} from '@/ee/shared/middleware/embedded/workflow/execution';
import {useGetConnectedUserQuery, useGetConnectedUsersQuery} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {
    useGetIntegrationInstanceConfigurationQuery,
    useGetIntegrationInstanceConfigurationsQuery,
} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetIntegrationVersionsQuery} from '@/ee/shared/queries/embedded/integrationVersions.queries';
import {useGetIntegrationVersionWorkflowsQuery} from '@/ee/shared/queries/embedded/integrationWorkflows.queries';
import {useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import AutomationExecutionSheet from '@/pages/automation/workflow-executions/components/workflow-execution-sheet/WorkflowExecutionSheet';
import useAutomationExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import FilterTitle from '@/shared/components/filters/FilterTitle';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import {useOnEnvironmentChange} from '@/shared/hooks/useOnEnvironmentChange';
import Footer from '@/shared/layout/Footer';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    WorkflowExecution as AutomationExecution,
    WorkflowExecutionFromJSON as AutomationExecutionFromJSON,
} from '@/shared/middleware/automation/workflow/execution';
import {ConnectedUserProjectsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ActivityIcon, RefreshCwIcon} from 'lucide-react';
import {useEffect, useMemo, useState} from 'react';
import {NavigateOptions, useNavigate, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useDebouncedCallback} from 'use-debounce';

import EmbeddedWorkflowExecutionsTable from './components/EmbeddedWorkflowExecutionsTable';
import EmbeddedWorkflowExecutionSheet from './components/workflow-execution-sheet/WorkflowExecutionSheet';

const ANY_FILTER_OPTION = {label: 'Any', value: ''};

const WORKFLOW_EXECUTION_STEPS = [
    {id: 'publishIntegration', label: 'Publish an integration', status: 'current' as const},
    {id: 'enableWorkflow', label: 'Enable a workflow for a connected user', status: 'upcoming' as const},
    {id: 'runWorkflow', label: 'Run it', status: 'upcoming' as const},
];

const jobStatusOptions = [
    ANY_FILTER_OPTION,
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Started,
        value: GetWorkflowExecutionsPageJobStatusEnum.Started,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Completed,
        value: GetWorkflowExecutionsPageJobStatusEnum.Completed,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Created,
        value: GetWorkflowExecutionsPageJobStatusEnum.Created,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Stopped,
        value: GetWorkflowExecutionsPageJobStatusEnum.Stopped,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.Failed,
        value: GetWorkflowExecutionsPageJobStatusEnum.Failed,
    },
    {
        label: GetWorkflowExecutionsPageJobStatusEnum.PaymentRequired,
        value: GetWorkflowExecutionsPageJobStatusEnum.PaymentRequired,
    },
];

type ConnectedUserProjectType = ConnectedUserProjectsQuery['connectedUserProjects'][number];

const ConnectedUserLabel = ({project}: {project: ConnectedUserProjectType}) => (
    <div className="flex items-center">
        <span className="mr-1">User {project.connectedUser.externalId}</span>
    </div>
);

const IntegrationLabel = ({integration}: {integration: Integration}) => (
    <div className="flex items-center">
        <span className="mr-1">{integration.name}</span>

        <span className="text-xs text-content-neutral-secondary">
            {integration?.tags?.map((tag) => tag.name).join(', ')}
        </span>
    </div>
);

export const WorkflowExecutions = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const [searchParams] = useSearchParams();

    const [connectedUserSearch, setConnectedUserSearch] = useState<string>('');
    const [filterConnectedUserId, setFilterConnectedUserId] = useState<number | undefined>(
        searchParams.get('connectedUserId') ? +searchParams.get('connectedUserId')! : undefined
    );
    const [filterEndDate, setFilterEndDate] = useState<Date | undefined>(
        searchParams.get('endDate') ? new Date(+searchParams.get('endDate')!) : undefined
    );
    const [filterIntegrationId, setFilterIntegrationId] = useState<number | undefined>(
        searchParams.get('integrationId') ? +searchParams.get('integrationId')! : undefined
    );
    const [filterIntegrationInstanceConfigurationId, setFilterIntegrationInstanceConfigurationId] = useState<
        number | undefined
    >(
        searchParams.get('integrationInstanceConfigurationId')
            ? +searchParams.get('integrationInstanceConfigurationId')!
            : undefined
    );
    const [filterPageNumber, setFilterPageNumber] = useState<number | undefined>(
        searchParams.get('pageNumber') ? +searchParams.get('pageNumber')! : undefined
    );
    const [filterSource, setFilterSource] = useState<WorkflowExecutionsSourceType>(
        getWorkflowExecutionsSource(searchParams.get('source'))
    );
    const [filterStatus, setFilterStatus] = useState<GetWorkflowExecutionsPageJobStatusEnum | undefined>(
        searchParams.get('status') ? (searchParams.get('status')! as GetWorkflowExecutionsPageJobStatusEnum) : undefined
    );
    const [filterStartDate, setFilterStartDate] = useState<Date | undefined>(
        searchParams.get('startDate') ? new Date(+searchParams.get('startDate')!) : undefined
    );
    const [filterWorkflowId, setFilterWorkflowId] = useState<string | undefined>();
    const [filtersInteracted, setFiltersInteracted] = useState<boolean>(
        !!searchParams.get('integrationId') || !!searchParams.get('integrationInstanceConfigurationId')
    );

    const navigate = useNavigate();

    const setAutomationExecutionId = useAutomationExecutionSheetStore((state) => state.setWorkflowExecutionId);
    const setAutomationExecutionSheetOpen = useAutomationExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );
    const setEmbeddedWorkflowExecutionId = useEmbeddedWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionId
    );
    const setEmbeddedWorkflowExecutionSheetOpen = useEmbeddedWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );

    const debouncedSetConnectedUserSearch = useDebouncedCallback(
        (search: string) => setConnectedUserSearch(search),
        300
    );

    const {data: integrationInstanceConfiguration} = useGetIntegrationInstanceConfigurationQuery(
        filterIntegrationInstanceConfigurationId!,
        !!filterIntegrationInstanceConfigurationId
    );

    const {data: integrationInstanceConfigurations} = useGetIntegrationInstanceConfigurationsQuery(
        {
            environmentId: currentEnvironmentId,
            includeAllFields: false,
            integrationId: filterIntegrationId,
        },
        filtersInteracted
    );

    const {data: integrations} = useGetIntegrationsQuery({includeAllFields: false}, filtersInteracted);

    const {data: connectedUsersPage} = useGetConnectedUsersQuery(
        {
            environmentId: currentEnvironmentId,
            integrationId: filterIntegrationId,
            ...(connectedUserSearch ? {search: connectedUserSearch} : {}),
        },
        filterSource !== WorkflowExecutionsSource.Automations
    );

    const {data: selectedConnectedUser} = useGetConnectedUserQuery(
        filterConnectedUserId!,
        !!filterConnectedUserId && filterSource !== WorkflowExecutionsSource.Automations
    );

    const {
        connectedUserProjects,
        refetchWorkflowExecutions,
        workflowExecutionPage,
        workflowExecutionsError,
        workflowExecutionsIsFetching,
        workflowExecutionsIsLoading,
    } = useWorkflowExecutions(filterSource, {
        connectedUserId: filterConnectedUserId,
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
        integrationId: filterIntegrationId,
        integrationInstanceConfigurationId: filterIntegrationInstanceConfigurationId,
        jobEndDate: filterEndDate,
        jobStartDate: filterStartDate,
        jobStatus: filterStatus,
        pageNumber: filterPageNumber,
        workflowId: filterWorkflowId,
    });

    const initialLoadComplete = useInitialLoadComplete(workflowExecutionsIsLoading);

    const {data: integrationVersions} = useGetIntegrationVersionsQuery(
        filterIntegrationId!,
        !!filterIntegrationId && !integrationInstanceConfiguration
    );

    const automations = useMemo(() => {
        const workflowsById = new Map<string, {id: string; label?: string | null}>();

        connectedUserProjects
            ?.filter(
                (connectedUserProject) =>
                    !filterConnectedUserId || +connectedUserProject.connectedUser.id === filterConnectedUserId
            )
            .flatMap((connectedUserProject) => connectedUserProject.connectedUserProjectWorkflows)
            .forEach((connectedUserProjectWorkflow) =>
                workflowsById.set(connectedUserProjectWorkflow.workflow.id, connectedUserProjectWorkflow.workflow)
            );

        return [...workflowsById.values()];
    }, [connectedUserProjects, filterConnectedUserId]);

    const workflowsIntegrationId = filterIntegrationId || integrationInstanceConfiguration?.integrationId;

    const workflowsIntegrationVersion = useMemo(() => {
        if (integrationInstanceConfiguration?.integrationVersion) {
            return integrationInstanceConfiguration.integrationVersion;
        }

        const publishedIntegrationVersions =
            integrationVersions
                ?.filter(
                    (integrationVersion) =>
                        integrationVersion.status === IntegrationStatus.Published &&
                        integrationVersion.version !== undefined
                )
                .map((integrationVersion) => integrationVersion.version!) ?? [];

        return publishedIntegrationVersions.length > 0 ? Math.max(...publishedIntegrationVersions) : undefined;
    }, [integrationInstanceConfiguration, integrationVersions]);

    const {data: workflows} = useGetIntegrationVersionWorkflowsQuery(
        workflowsIntegrationId!,
        workflowsIntegrationVersion!,
        false,
        !!workflowsIntegrationId && !!workflowsIntegrationVersion
    );

    const connectedUsers = useMemo(() => {
        const connectedUsersPageContent = connectedUsersPage?.content as ConnectedUser[] | undefined;

        if (
            !selectedConnectedUser ||
            connectedUsersPageContent?.some((connectedUser) => connectedUser.id === selectedConnectedUser.id)
        ) {
            return connectedUsersPageContent;
        }

        return [selectedConnectedUser, ...(connectedUsersPageContent ?? [])];
    }, [connectedUsersPage, selectedConnectedUser]);

    const hasActiveFilter =
        !!filterStatus ||
        !!filterConnectedUserId ||
        !!filterIntegrationId ||
        !!filterWorkflowId ||
        !!filterStartDate ||
        !!filterEndDate ||
        !!filterIntegrationInstanceConfigurationId ||
        !!filterPageNumber ||
        filterSource !== WorkflowExecutionsSource.Any;

    const workflowExecutions = workflowExecutionPage?.content?.map((workflowExecution: object) => {
        if (filterSource === WorkflowExecutionsSource.Any) {
            return toAnyWorkflowExecutionRow(workflowExecution);
        }

        return filterSource === WorkflowExecutionsSource.Automations
            ? AutomationExecutionFromJSON(workflowExecution)
            : EmbeddedWorkflowExecutionFromJSON(workflowExecution);
    });

    const isFirstRun =
        !workflowExecutionsIsLoading && !workflowExecutionsError && !hasActiveFilter && !workflowExecutions?.length;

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

    const activeFilters = useMemo(
        () =>
            getWorkflowExecutionsFilters({
                connectedUserId: filterConnectedUserId,
                connectedUserProjects,
                connectedUsers,
                endDate: filterEndDate,
                integrationId: filterIntegrationId,
                integrationInstanceConfiguration,
                integrationInstanceConfigurationId: filterIntegrationInstanceConfigurationId,
                integrationInstanceConfigurations,
                integrations,
                source: filterSource,
                startDate: filterStartDate,
                status: filterStatus,
                workflowId: filterWorkflowId,
                workflows:
                    filterSource === WorkflowExecutionsSource.Automations
                        ? automations.map((workflow) => ({id: workflow.id, label: workflow.label ?? undefined}))
                        : workflows,
            }),
        [
            automations,
            connectedUserProjects,
            connectedUsers,
            filterConnectedUserId,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterSource,
            filterStartDate,
            filterStatus,
            filterWorkflowId,
            integrationInstanceConfiguration,
            integrationInstanceConfigurations,
            integrations,
            workflows,
        ]
    );

    function filter(
        source: WorkflowExecutionsSourceType,
        status?: GetWorkflowExecutionsPageJobStatusEnum,
        startDate?: Date,
        endDate?: Date,
        integrationId?: number,
        integrationInstanceConfigurationId?: number,
        connectedUserId?: number,
        workflowId?: string,
        pageNumber?: number,
        navigateOptions?: NavigateOptions
    ) {
        void navigate(
            `/embedded/workflow-executions?source=${source}&status=${status ? status : ''}&startDate=${startDate ? startDate.getTime() : ''}&endDate=${endDate ? endDate.getTime() : ''}&integrationId=${integrationId ? integrationId : ''}&integrationInstanceConfigurationId=${integrationInstanceConfigurationId ? integrationInstanceConfigurationId : ''}&connectedUserId=${connectedUserId ? connectedUserId : ''}&workflowId=${workflowId ? workflowId : ''}&pageNumber=${pageNumber ? pageNumber : ''}`,
            navigateOptions
        );
    }

    const handleSourceChange = (value: string) => {
        const source = getWorkflowExecutionsSource(value);

        setFilterSource(source);
        setFilterPageNumber(undefined);
        setFilterWorkflowId(undefined);

        filter(
            source,
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            undefined,
            undefined
        );
    };

    const handleConnectedUserSearchChange = (search: string) => {
        if (search) {
            debouncedSetConnectedUserSearch(search);
        } else {
            debouncedSetConnectedUserSearch.cancel();

            setConnectedUserSearch('');
        }
    };

    const handleEndDateChange = (date?: Date) => {
        const normalizedDate = date
            ? new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate(), 23, 59, 59, 999))
            : undefined;

        setFilterEndDate(normalizedDate);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            normalizedDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            filterWorkflowId,
            undefined
        );
    };

    const handleIntegrationChange = (item?: ComboBoxItemType) => {
        let integrationId;

        if (item?.value) {
            integrationId = Number(item.value);
        }

        setFilterIntegrationId(integrationId);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            filterEndDate,
            integrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            filterWorkflowId,
            undefined
        );
    };

    const handleIntegrationInstanceConfigurationChange = (item?: ComboBoxItemType) => {
        let integrationInstanceConfigurationId;

        if (item?.value) {
            integrationInstanceConfigurationId = Number(item.value);
        }

        setFilterIntegrationInstanceConfigurationId(integrationInstanceConfigurationId);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            integrationInstanceConfigurationId,
            filterConnectedUserId,
            filterWorkflowId,
            undefined
        );
    };

    const handlePaginationClick = (pageNumber: number) => {
        setFilterPageNumber(pageNumber);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            filterWorkflowId,
            pageNumber
        );
    };

    const handleStartDateChange = (date?: Date) => {
        const normalizedDate = date
            ? new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate(), 0, 0, 0, 0))
            : undefined;

        setFilterStartDate(normalizedDate);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            filterStatus,
            normalizedDate,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            filterWorkflowId,
            undefined
        );
    };

    const handleStatusChange = (item?: ComboBoxItemType) => {
        let status;

        if (item?.value) {
            status = item.value as GetWorkflowExecutionsPageJobStatusEnum;
        }

        setFilterStatus(status);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            status,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            filterWorkflowId,
            undefined
        );
    };

    const handleConnectedUserChange = (item?: ComboBoxItemType) => {
        let connectedUserId;

        if (item?.value) {
            connectedUserId = Number(item.value);
        }

        setFilterConnectedUserId(connectedUserId);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            connectedUserId,
            filterWorkflowId,
            undefined
        );
    };

    const handleWorkflowChange = (item?: ComboBoxItemType) => {
        let workflowId;

        if (item?.value) {
            workflowId = item.value;
        }

        setFilterWorkflowId(workflowId);
        setFilterPageNumber(undefined);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            filterIntegrationInstanceConfigurationId,
            filterConnectedUserId,
            workflowId,
            undefined
        );
    };

    useOnEnvironmentChange(() => {
        setFilterConnectedUserId(undefined);
        setFilterIntegrationInstanceConfigurationId(undefined);
        setFilterPageNumber(undefined);
        setFilterWorkflowId(undefined);

        filter(
            filterSource,
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterIntegrationId,
            undefined,
            undefined,
            undefined,
            undefined,
            {replace: true}
        );
    });

    const linkedExecutionSource = getWorkflowExecutionsSource(searchParams.get('source'));
    const linkedExecutionIdParameter = searchParams.get('id');

    useEffect(() => {
        const linkedExecutionId = Number.parseInt(linkedExecutionIdParameter ?? '', 10);

        if (!Number.isInteger(linkedExecutionId) || linkedExecutionId <= 0) {
            return;
        }

        if (linkedExecutionSource === WorkflowExecutionsSource.Automations) {
            setEmbeddedWorkflowExecutionSheetOpen(false);
            setAutomationExecutionId(linkedExecutionId, 'JOB');
            setAutomationExecutionSheetOpen(true);
        } else {
            setAutomationExecutionSheetOpen(false);
            setEmbeddedWorkflowExecutionId(linkedExecutionId);
            setEmbeddedWorkflowExecutionSheetOpen(true);
        }
    }, [
        linkedExecutionIdParameter,
        linkedExecutionSource,
        setAutomationExecutionId,
        setAutomationExecutionSheetOpen,
        setEmbeddedWorkflowExecutionId,
        setEmbeddedWorkflowExecutionSheetOpen,
    ]);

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
                    <div className="flex flex-col space-y-2">
                        <Label>Source</Label>

                        <Select onValueChange={handleSourceChange} value={filterSource}>
                            <SelectTrigger aria-label="Source" className="w-full bg-background">
                                <SelectValue placeholder="Select source" />
                            </SelectTrigger>

                            <SelectContent>
                                {WORKFLOW_EXECUTIONS_SOURCE_OPTIONS.map((option) => (
                                    <SelectItem key={option.value} value={option.value}>
                                        {option.label}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>
                    </div>

                    <div className="flex flex-col space-y-2">
                        <Label>Status</Label>

                        <ComboBox items={jobStatusOptions} onChange={handleStatusChange} value={filterStatus} />
                    </div>

                    <div className="flex flex-col space-y-2">
                        <Label>Start date</Label>

                        <DatePicker onChange={handleStartDateChange} value={filterStartDate} />
                    </div>

                    <div className="flex flex-col space-y-2">
                        <Label>End date</Label>

                        <DatePicker onChange={handleEndDateChange} value={filterEndDate} />
                    </div>

                    {filterSource === WorkflowExecutionsSource.Integrations && (
                        <div className="flex flex-col space-y-2">
                            <Label>Integration</Label>

                            <ComboBox
                                emptyMessage={!integrations ? 'Loading...' : 'No item found.'}
                                items={[
                                    ANY_FILTER_OPTION,
                                    ...(integrations?.map((integration) => ({
                                        label: <IntegrationLabel integration={integration} />,
                                        value: integration.id,
                                    })) ?? []),
                                ]}
                                onChange={handleIntegrationChange}
                                onOpen={() => setFiltersInteracted(true)}
                                value={filterIntegrationId}
                            />
                        </div>
                    )}

                    {filterSource === WorkflowExecutionsSource.Integrations && (
                        <div className="flex flex-col space-y-2">
                            <Label>Instance Configuration</Label>

                            <ComboBox
                                emptyMessage={!integrationInstanceConfigurations ? 'Loading...' : 'No item found.'}
                                items={[
                                    ANY_FILTER_OPTION,
                                    ...(integrationInstanceConfigurations?.map((integrationInstanceConfiguration) => ({
                                        label: (
                                            <span className="flex items-center">
                                                <span className="mr-1">
                                                    {getIntegrationInstanceConfigurationIntegrationName(
                                                        integrationInstanceConfiguration,
                                                        integrations
                                                    )}
                                                </span>

                                                <span className="text-xs text-content-neutral-secondary">
                                                    {integrationInstanceConfiguration?.tags
                                                        ?.map((tag) => tag.name)
                                                        .join(', ')}
                                                </span>
                                            </span>
                                        ),
                                        value: integrationInstanceConfiguration.id,
                                    })) ?? []),
                                ]}
                                onChange={handleIntegrationInstanceConfigurationChange}
                                onOpen={() => setFiltersInteracted(true)}
                                value={filterIntegrationInstanceConfigurationId}
                            />
                        </div>
                    )}

                    {filterSource !== WorkflowExecutionsSource.Automations && (
                        <div className="flex flex-col space-y-2">
                            <Label>Connected User</Label>

                            <ComboBox
                                emptyMessage={!connectedUsers ? 'Loading...' : 'No item found.'}
                                items={[
                                    ANY_FILTER_OPTION,
                                    ...(connectedUsers?.map((connectedUser) => ({
                                        label: `User ${connectedUser.externalId}`,
                                        value: connectedUser.id,
                                    })) ?? []),
                                ]}
                                onChange={handleConnectedUserChange}
                                onSearchChange={handleConnectedUserSearchChange}
                                value={filterConnectedUserId}
                            />
                        </div>
                    )}

                    {filterSource === WorkflowExecutionsSource.Automations && (
                        <div className="flex flex-col space-y-2">
                            <Label>Connected Users</Label>

                            <ComboBox
                                items={[
                                    ANY_FILTER_OPTION,
                                    ...(connectedUserProjects?.map((connectedUserProject) => ({
                                        label: <ConnectedUserLabel project={connectedUserProject} />,
                                        value: +connectedUserProject.connectedUser.id,
                                    })) ?? []),
                                ]}
                                onChange={handleConnectedUserChange}
                                value={filterConnectedUserId}
                            />
                        </div>
                    )}

                    {filterSource === WorkflowExecutionsSource.Automations && (
                        <div className="flex flex-col space-y-2">
                            <Label>Workflow</Label>

                            <ComboBox
                                items={[
                                    ANY_FILTER_OPTION,
                                    ...automations.map((workflow) => ({
                                        label: workflow.label || 'undefined label',
                                        value: workflow.id,
                                    })),
                                ]}
                                maxHeight
                                name="workflow"
                                onChange={handleWorkflowChange}
                                value={filterWorkflowId}
                            />
                        </div>
                    )}

                    {filterSource === WorkflowExecutionsSource.Integrations && (
                        <div className="flex flex-col space-y-2">
                            <Label>Workflow</Label>

                            <ComboBox
                                items={[
                                    ANY_FILTER_OPTION,
                                    ...(workflows?.map((workflow) => ({
                                        label: workflow.label || 'undefined label',
                                        value: workflow.id,
                                    })) ?? []),
                                ]}
                                maxHeight
                                name="workflow"
                                onChange={handleWorkflowChange}
                                value={filterWorkflowId}
                            />
                        </div>
                    )}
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
                    <EmptyState
                        description="Each time an integration or automation workflow runs for a connected user, the run is recorded here with its status, timing and the output of each step."
                        docsLink={{href: EMBEDDED_WORKFLOW_EXECUTIONS_DOCUMENTATION_URL, label: 'How executions work'}}
                        icon={<ActivityIcon />}
                        title="No workflow executions yet"
                    >
                        <JourneySteps aria-label="Getting started" steps={WORKFLOW_EXECUTION_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>

            <AutomationExecutionSheet />

            <EmbeddedWorkflowExecutionSheet />
        </LayoutContainer>
    );
};
