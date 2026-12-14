import {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {useWorkflowExecutions} from '@/ee/pages/embedded/workflow-executions/hooks/useWorkflowExecutions';
import useEmbeddedWorkflowExecutionSheetStore from '@/ee/pages/embedded/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {toAnyWorkflowExecutionRow} from '@/ee/pages/embedded/workflow-executions/utils/anyWorkflowExecutions';
import {getWorkflowExecutionsFilters} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsFilters';
import {
    WorkflowExecutionsSource,
    WorkflowExecutionsSourceType,
    getWorkflowExecutionsSource,
} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsSources';
import {IntegrationStatus} from '@/ee/shared/middleware/embedded/configuration';
import {ConnectedUser} from '@/ee/shared/middleware/embedded/connected-user';
import {
    GetWorkflowExecutionsPageJobStatusEnum,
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
import useAutomationExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import {useOnEnvironmentChange} from '@/shared/hooks/useOnEnvironmentChange';
import {WorkflowExecutionFromJSON as AutomationExecutionFromJSON} from '@/shared/middleware/automation/workflow/execution';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useMemo, useState} from 'react';
import {NavigateOptions, useNavigate, useSearchParams} from 'react-router-dom';
import {useDebouncedCallback} from 'use-debounce';

export const useEmbeddedWorkflowExecutionsPage = (basePath = '/embedded/workflow-executions') => {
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
            `${basePath}?source=${source}&status=${status ? status : ''}&startDate=${startDate ? startDate.getTime() : ''}&endDate=${endDate ? endDate.getTime() : ''}&integrationId=${integrationId ? integrationId : ''}&integrationInstanceConfigurationId=${integrationInstanceConfigurationId ? integrationInstanceConfigurationId : ''}&connectedUserId=${connectedUserId ? connectedUserId : ''}&workflowId=${workflowId ? workflowId : ''}&pageNumber=${pageNumber ? pageNumber : ''}`,
            navigateOptions
        );
    }

    const handleClearFilters = () => {
        setFilterConnectedUserId(undefined);
        setFilterEndDate(undefined);
        setFilterIntegrationId(undefined);
        setFilterIntegrationInstanceConfigurationId(undefined);
        setFilterPageNumber(undefined);
        setFilterSource(WorkflowExecutionsSource.Any);
        setFilterStartDate(undefined);
        setFilterStatus(undefined);
        setFilterWorkflowId(undefined);

        filter(WorkflowExecutionsSource.Any);
    };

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

    return {
        activeFilters,
        automations,
        connectedUserProjects,
        connectedUsers,
        filterConnectedUserId,
        filterEndDate,
        filterIntegrationId,
        filterIntegrationInstanceConfigurationId,
        filterPageNumber,
        filterSource,
        filterStartDate,
        filterStatus,
        filterWorkflowId,
        handleClearFilters,
        handleConnectedUserChange,
        handleConnectedUserSearchChange,
        handleEndDateChange,
        handleIntegrationChange,
        handleIntegrationInstanceConfigurationChange,
        handlePaginationClick,
        handleSourceChange,
        handleStartDateChange,
        handleStatusChange,
        handleWorkflowChange,
        hasActiveFilter,
        initialLoadComplete,
        integrationInstanceConfigurations,
        integrations,
        isFirstRun,
        refetchWorkflowExecutions,
        setFiltersInteracted,
        workflowExecutionPage,
        workflowExecutions,
        workflowExecutionsError,
        workflowExecutionsIsFetching,
        workflowExecutionsIsLoading,
        workflows,
    };
};
