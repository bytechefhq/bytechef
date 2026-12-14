import {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useWorkflowExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {getWorkflowsProjectVersion} from '@/pages/automation/workflow-executions/utils/workflowExecutionsFilters';
import {DEFAULT_WORKFLOW_EXECUTIONS_SOURCE} from '@/pages/automation/workflow-executions/utils/workflowExecutionsSources';
import {useOnEnvironmentChange} from '@/shared/hooks/useOnEnvironmentChange';
import {
    GetWorkflowExecutionsPageJobStatusEnum,
    GetWorkflowExecutionsPageSourceEnum,
    WorkflowExecutionFromJSON,
} from '@/shared/middleware/automation/workflow/execution';
import {
    useGetProjectDeploymentQuery,
    useGetWorkspaceProjectDeploymentsQuery,
} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetProjectVersionWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useGetWorkspaceProjectWorkflowExecutionsQuery} from '@/shared/queries/automation/workflowExecutions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useState} from 'react';
import {NavigateOptions, useNavigate, useSearchParams} from 'react-router-dom';

const getSourceSearchParameter = (source: string | null): GetWorkflowExecutionsPageSourceEnum =>
    Object.values(GetWorkflowExecutionsPageSourceEnum).find((sourceValue) => sourceValue === source) ||
    DEFAULT_WORKFLOW_EXECUTIONS_SOURCE;

export const useWorkflowExecutions = (basePath = '/automation/workflow-executions') => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const [searchParams] = useSearchParams();

    const [filterEndDate, setFilterEndDate] = useState<Date | undefined>(
        searchParams.get('endDate') ? new Date(+searchParams.get('endDate')!) : undefined
    );
    const [filterPageNumber, setFilterPageNumber] = useState<number | undefined>(
        searchParams.get('pageNumber') ? +searchParams.get('pageNumber')! : undefined
    );
    const [filterProjectId, setFilterProjectId] = useState<number | undefined>(
        searchParams.get('projectId') ? +searchParams.get('projectId')! : undefined
    );
    const [filterSource, setFilterSource] = useState<GetWorkflowExecutionsPageSourceEnum>(
        getSourceSearchParameter(searchParams.get('source'))
    );
    const [filterProjectDeploymentId, setFilterProjectDeploymentId] = useState<number | undefined>(
        searchParams.get('projectDeploymentId') ? +searchParams.get('projectDeploymentId')! : undefined
    );
    const [filterStatus, setFilterStatus] = useState<GetWorkflowExecutionsPageJobStatusEnum | undefined>(
        searchParams.get('status') ? (searchParams.get('status')! as GetWorkflowExecutionsPageJobStatusEnum) : undefined
    );
    const [filterStartDate, setFilterStartDate] = useState<Date | undefined>(
        searchParams.get('startDate') ? new Date(+searchParams.get('startDate')!) : undefined
    );
    const [filterWorkflowId, setFilterWorkflowId] = useState<string | undefined>();
    const [filtersInteracted, setFiltersInteracted] = useState<boolean>(
        !!searchParams.get('projectId') || !!searchParams.get('projectDeploymentId')
    );

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const navigate = useNavigate();

    const setWorkflowExecutionId = useWorkflowExecutionSheetStore((state) => state.setWorkflowExecutionId);
    const setWorkflowExecutionSheetOpen = useWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );

    const {data: projectDeployment} = useGetProjectDeploymentQuery(
        filterProjectDeploymentId!,
        !!filterProjectDeploymentId
    );

    const {data: projectDeployments} = useGetWorkspaceProjectDeploymentsQuery(
        {
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId!,
            includeAllFields: false,
            projectId: filterProjectId,
        },
        filtersInteracted
    );

    const {data: projects} = useGetWorkspaceProjectsQuery(
        {id: currentWorkspaceId!, includeAllFields: false},
        filtersInteracted
    );

    const {
        data: workflowExecutionPage,
        error: workflowExecutionsError,
        isFetching: workflowExecutionsIsFetching,
        isLoading: workflowExecutionsIsLoading,
        refetch: refetchWorkflowExecutions,
    } = useGetWorkspaceProjectWorkflowExecutionsQuery({
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
        jobEndDate: filterEndDate,
        jobStartDate: filterStartDate,
        jobStatus: filterStatus,
        pageNumber: filterPageNumber,
        projectDeploymentId: filterProjectDeploymentId,
        projectId: filterProjectId,
        source: filterSource,
        workflowId: filterWorkflowId,
    });

    const workflowsProjectVersion = getWorkflowsProjectVersion({
        projectDeployment,
        projectId: filterProjectId,
        projects,
    });

    const {data: workflows} = useGetProjectVersionWorkflowsQuery(
        filterProjectId!,
        workflowsProjectVersion!,
        false,
        filterProjectId != null && workflowsProjectVersion != null
    );

    const hasActiveFilters =
        filterSource !== DEFAULT_WORKFLOW_EXECUTIONS_SOURCE ||
        !!filterStatus ||
        !!filterStartDate ||
        !!filterEndDate ||
        !!filterProjectId ||
        !!filterProjectDeploymentId ||
        !!filterWorkflowId;

    const workflowExecutions = workflowExecutionPage?.content?.map((workflowExecution: object) =>
        WorkflowExecutionFromJSON(workflowExecution)
    );

    function filter(
        status?: GetWorkflowExecutionsPageJobStatusEnum,
        startDate?: Date,
        endDate?: Date,
        projectId?: number,
        projectDeploymentId?: number,
        workflowId?: string,
        pageNumber?: number,
        source: GetWorkflowExecutionsPageSourceEnum = filterSource,
        navigateOptions?: NavigateOptions
    ) {
        void navigate(
            `${basePath}?source=${source}&status=${status ? status : ''}&startDate=${startDate ? startDate.getTime() : ''}&endDate=${endDate ? endDate.getTime() : ''}&projectId=${projectId ? projectId : ''}&projectDeploymentId=${projectDeploymentId ? projectDeploymentId : ''}&workflowId=${workflowId ? workflowId : ''}&pageNumber=${pageNumber ? pageNumber : ''}`,
            navigateOptions
        );
    }

    const handleClearFilters = () => {
        setFilterEndDate(undefined);
        setFilterPageNumber(undefined);
        setFilterProjectDeploymentId(undefined);
        setFilterProjectId(undefined);
        setFilterStartDate(undefined);
        setFilterStatus(undefined);
        setFilterSource(DEFAULT_WORKFLOW_EXECUTIONS_SOURCE);
        setFilterWorkflowId(undefined);

        filter(
            undefined,
            undefined,
            undefined,
            undefined,
            undefined,
            undefined,
            undefined,
            DEFAULT_WORKFLOW_EXECUTIONS_SOURCE
        );
    };

    const handleEndDateChange = (date?: Date) => {
        const normalizedDate = date
            ? new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()))
            : undefined;

        setFilterEndDate(normalizedDate);
        setFilterPageNumber(undefined);

        filter(
            filterStatus,
            filterStartDate,
            normalizedDate,
            filterProjectId,
            filterProjectDeploymentId,
            filterWorkflowId,
            undefined
        );
    };

    const handlePaginationClick = (pageNumber: number) => {
        setFilterPageNumber(pageNumber);

        filter(
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterProjectId,
            filterProjectDeploymentId,
            filterWorkflowId,
            pageNumber
        );
    };

    const handleProjectChange = (item?: ComboBoxItemType) => {
        let projectId;

        if (item?.value) {
            projectId = Number(item.value);
        }

        setFilterProjectId(projectId);
        setFilterPageNumber(undefined);

        filter(
            filterStatus,
            filterStartDate,
            filterEndDate,
            projectId,
            filterProjectDeploymentId,
            filterWorkflowId,
            undefined
        );
    };

    const handleProjectDeploymentChange = (item?: ComboBoxItemType) => {
        let projectDeploymentId;

        if (item?.value) {
            projectDeploymentId = Number(item.value);
        }

        setFilterProjectDeploymentId(projectDeploymentId);
        setFilterPageNumber(undefined);

        filter(
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterProjectId,
            projectDeploymentId,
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
            status,
            filterStartDate,
            filterEndDate,
            filterProjectId,
            filterProjectDeploymentId,
            filterWorkflowId,
            undefined
        );
    };

    const handleSourceChange = (source: GetWorkflowExecutionsPageSourceEnum) => {
        setFilterSource(source);
        setFilterPageNumber(undefined);
        setFilterProjectDeploymentId(undefined);

        filter(
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterProjectId,
            undefined,
            filterWorkflowId,
            undefined,
            source
        );
    };

    const handleStartDateChange = (date?: Date) => {
        const normalizedDate = date
            ? new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate(), 0, 0, 0, 0))
            : undefined;

        setFilterStartDate(normalizedDate);
        setFilterPageNumber(undefined);

        filter(
            filterStatus,
            normalizedDate,
            filterEndDate,
            filterProjectId,
            filterProjectDeploymentId,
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
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterProjectId,
            filterProjectDeploymentId,
            workflowId,
            undefined
        );
    };

    useOnEnvironmentChange(() => {
        setFilterPageNumber(undefined);
        setFilterProjectDeploymentId(undefined);
        setFilterWorkflowId(undefined);

        filter(
            filterStatus,
            filterStartDate,
            filterEndDate,
            filterProjectId,
            undefined,
            undefined,
            undefined,
            filterSource,
            {replace: true}
        );
    });

    const linkedExecutionIdParameter = searchParams.get('id');

    useEffect(() => {
        const linkedExecutionId = Number.parseInt(linkedExecutionIdParameter ?? '', 10);

        if (Number.isInteger(linkedExecutionId) && linkedExecutionId > 0) {
            setWorkflowExecutionId(linkedExecutionId, 'JOB');
            setWorkflowExecutionSheetOpen(true);
        }
    }, [linkedExecutionIdParameter, setWorkflowExecutionId, setWorkflowExecutionSheetOpen]);

    return {
        currentEnvironmentId,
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
        setFiltersInteracted,
        workflowExecutionPage,
        workflowExecutions,
        workflowExecutionsError,
        workflowExecutionsIsFetching,
        workflowExecutionsIsLoading,
        workflows,
    };
};
