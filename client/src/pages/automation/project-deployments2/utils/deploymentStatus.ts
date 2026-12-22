import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {
    ProjectBasic,
    ProjectDeployment,
    ProjectStatus,
    ProjectVersion,
} from '@/shared/middleware/automation/configuration';

export type DeploymentStatusFilterType = 'all' | 'attention' | 'disabled' | 'enabled' | 'updateAvailable';

export type DeploymentSortKeyType = 'lastRun' | 'name' | 'version';

export type DeploymentAttentionType =
    {failedAt?: Date; kind: 'failedRun'; workflowCount: number; workflowId?: string} | {kind: 'noEnabledWorkflows'};

export interface DeploymentGroupI {
    deployments: ProjectDeployment[];
    kind: 'all' | 'attention' | 'rest';
}

export interface DeploymentGroupFreezeI {
    attentionIds: Set<number>;
    knownIds: Set<number>;
}

export interface DeploymentProjectGroupI {
    deployments: ProjectDeployment[];
    projectId?: number;
    projectName: string;
}

type DeploymentProjectType = Pick<ProjectBasic, 'id' | 'name'>;

export const DEPLOYMENT_STATUS_FILTERS: DeploymentStatusFilterType[] = [
    'all',
    'attention',
    'updateAvailable',
    'enabled',
    'disabled',
];

export const DEPLOYMENT_STATUS_FILTER_LABELS: Record<DeploymentStatusFilterType, string> = {
    all: 'All',
    attention: 'Needs attention',
    disabled: 'Disabled',
    enabled: 'Enabled',
    updateAvailable: 'Update available',
};

export const DEPLOYMENT_SORT_KEYS: DeploymentSortKeyType[] = ['name', 'lastRun', 'version'];

export const DEPLOYMENT_SORT_KEY_LABELS: Record<DeploymentSortKeyType, string> = {
    lastRun: 'Last run',
    name: 'Name',
    version: 'Version',
};

export const DEFAULT_DEPLOYMENT_SORT_DIRECTIONS: Record<DeploymentSortKeyType, SortDirectionType> = {
    lastRun: 'desc',
    name: 'asc',
    version: 'desc',
};

export const DEFAULT_DEPLOYMENT_SORT: ListSortI<DeploymentSortKeyType> = {direction: 'asc', key: 'name'};

const FAILED_RUN_STATUSES = new Set<string>(['FAILED', 'PAYMENT_REQUIRED']);

const UNKNOWN_PROJECT_LABEL = 'Unknown project';

export const getDeploymentSortDirectionLabel = (key: DeploymentSortKeyType, direction: SortDirectionType) => {
    if (key === 'name') {
        return direction === 'asc' ? 'A to Z' : 'Z to A';
    }

    if (key === 'version') {
        return direction === 'desc' ? 'Highest first' : 'Lowest first';
    }

    return direction === 'desc' ? 'Newest first' : 'Oldest first';
};

export function getDeploymentAttention(deployment: ProjectDeployment): DeploymentAttentionType | undefined {
    const deploymentWorkflows = deployment.projectDeploymentWorkflows ?? [];

    if (!deployment.enabled || deploymentWorkflows.length === 0) {
        return undefined;
    }

    const enabledWorkflows = deploymentWorkflows.filter((deploymentWorkflow) => deploymentWorkflow.enabled);

    if (enabledWorkflows.length === 0) {
        return {kind: 'noEnabledWorkflows'};
    }

    const failedWorkflows = enabledWorkflows.filter(
        (deploymentWorkflow) =>
            deploymentWorkflow.lastExecutionStatus && FAILED_RUN_STATUSES.has(deploymentWorkflow.lastExecutionStatus)
    );

    if (failedWorkflows.length === 0) {
        return undefined;
    }

    const latestFailedWorkflow = failedWorkflows.reduce((latestWorkflow, deploymentWorkflow) => {
        const executionDate = deploymentWorkflow.lastExecutionDate;
        const latestDate = latestWorkflow.lastExecutionDate;

        return executionDate && (!latestDate || executionDate > latestDate) ? deploymentWorkflow : latestWorkflow;
    }, failedWorkflows[0]);

    return {
        failedAt: latestFailedWorkflow.lastExecutionDate,
        kind: 'failedRun',
        workflowCount: failedWorkflows.length,
        workflowId: latestFailedWorkflow.workflowId,
    };
}

export function getLatestPublishedVersion(projectVersions?: ProjectVersion[]): number | undefined {
    const publishedVersions = (projectVersions ?? [])
        .filter((projectVersion) => projectVersion.status === ProjectStatus.Published)
        .map((projectVersion) => projectVersion.version ?? 0);

    return publishedVersions.length > 0 ? Math.max(...publishedVersions) : undefined;
}

export function isUpdateAvailable(deployment: ProjectDeployment, latestPublishedVersion?: number): boolean {
    return (
        latestPublishedVersion !== undefined &&
        deployment.projectVersion !== undefined &&
        latestPublishedVersion > deployment.projectVersion
    );
}

export function isDeploymentInAttention(deployment: ProjectDeployment, freeze?: DeploymentGroupFreezeI): boolean {
    if (freeze && deployment.id !== undefined && freeze.knownIds.has(deployment.id)) {
        return freeze.attentionIds.has(deployment.id);
    }

    return getDeploymentAttention(deployment) !== undefined;
}

const findProject = (deployment: ProjectDeployment, projects: DeploymentProjectType[] | undefined) =>
    projects?.find((project) => project.id === deployment.projectId);

export function matchesDeploymentStatusFilter(
    deployment: ProjectDeployment,
    latestPublishedVersions: Map<number, number>,
    statusFilter: DeploymentStatusFilterType,
    freeze?: DeploymentGroupFreezeI
): boolean {
    switch (statusFilter) {
        case 'attention':
            return isDeploymentInAttention(deployment, freeze);
        case 'disabled':
            return !deployment.enabled;
        case 'enabled':
            return !!deployment.enabled;
        case 'updateAvailable':
            return (
                deployment.projectId !== undefined &&
                isUpdateAvailable(deployment, latestPublishedVersions.get(deployment.projectId))
            );
        default:
            return true;
    }
}

export function countDeploymentsByStatusFilter(
    deployments: ProjectDeployment[],
    latestPublishedVersions: Map<number, number>,
    freeze?: DeploymentGroupFreezeI
): Record<DeploymentStatusFilterType, number> {
    return Object.fromEntries(
        DEPLOYMENT_STATUS_FILTERS.map((statusFilter) => [
            statusFilter,
            deployments.filter((deployment) =>
                matchesDeploymentStatusFilter(deployment, latestPublishedVersions, statusFilter, freeze)
            ).length,
        ])
    ) as Record<DeploymentStatusFilterType, number>;
}

export function matchesDeploymentSearch(
    deployment: ProjectDeployment,
    projects: DeploymentProjectType[] | undefined,
    searchText: string
): boolean {
    const normalizedSearchText = searchText.trim().toLowerCase();

    if (!normalizedSearchText) {
        return true;
    }

    const projectName = findProject(deployment, projects)?.name ?? '';

    return [deployment.name, projectName].some((text) => text.toLowerCase().includes(normalizedSearchText));
}

export function sortDeployments(
    deployments: ProjectDeployment[],
    sort: ListSortI<DeploymentSortKeyType>
): ProjectDeployment[] {
    const directionFactor = sort.direction === 'asc' ? 1 : -1;

    const compareByKey = (firstDeployment: ProjectDeployment, secondDeployment: ProjectDeployment) => {
        if (sort.key === 'lastRun') {
            return compareOptionalDates(
                firstDeployment.lastExecutionDate,
                secondDeployment.lastExecutionDate,
                sort.direction
            );
        }

        if (sort.key === 'version') {
            return ((firstDeployment.projectVersion ?? 0) - (secondDeployment.projectVersion ?? 0)) * directionFactor;
        }

        return nameCollator.compare(firstDeployment.name, secondDeployment.name) * directionFactor;
    };

    return [...deployments].sort((firstDeployment, secondDeployment) => {
        const comparison = compareByKey(firstDeployment, secondDeployment);

        return comparison || nameCollator.compare(firstDeployment.name, secondDeployment.name);
    });
}

export function groupDeploymentsByProject(
    deployments: ProjectDeployment[],
    projects: DeploymentProjectType[] | undefined
): DeploymentProjectGroupI[] {
    const groups = new Map<number | undefined, DeploymentProjectGroupI>();

    deployments.forEach((deployment) => {
        const project = findProject(deployment, projects);
        const groupKey = project ? deployment.projectId : undefined;

        const group = groups.get(groupKey) ?? {
            deployments: [],
            projectId: groupKey,
            projectName: project?.name ?? UNKNOWN_PROJECT_LABEL,
        };

        group.deployments.push(deployment);

        groups.set(groupKey, group);
    });

    return [...groups.values()].sort((firstGroup, secondGroup) => {
        if (firstGroup.projectId === undefined) {
            return 1;
        }

        if (secondGroup.projectId === undefined) {
            return -1;
        }

        return nameCollator.compare(firstGroup.projectName, secondGroup.projectName);
    });
}

export function buildDeploymentGroups(
    visibleDeployments: ProjectDeployment[],
    freeze: DeploymentGroupFreezeI | undefined
): DeploymentGroupI[] {
    const attentionDeployments = visibleDeployments.filter((deployment) => isDeploymentInAttention(deployment, freeze));

    if (attentionDeployments.length === 0) {
        return [{deployments: visibleDeployments, kind: 'all'}];
    }

    return [
        {deployments: attentionDeployments, kind: 'attention'},
        {
            deployments: visibleDeployments.filter((deployment) => !attentionDeployments.includes(deployment)),
            kind: 'rest',
        },
    ];
}

export function freezeDeploymentGroups(deployments: ProjectDeployment[]): DeploymentGroupFreezeI {
    const knownIds = new Set<number>();
    const attentionIds = new Set<number>();

    deployments.forEach((deployment) => {
        if (deployment.id === undefined) {
            return;
        }

        knownIds.add(deployment.id);

        if (getDeploymentAttention(deployment)) {
            attentionIds.add(deployment.id);
        }
    });

    return {attentionIds, knownIds};
}
