import {IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';

export type ConfigurationStatusFilterType = 'all' | 'disabled' | 'enabled' | 'updateAvailable';

export type ConfigurationSortKeyType = 'lastRun' | 'name' | 'version';

export interface ConfigurationIntegrationGroupI {
    configurations: IntegrationInstanceConfiguration[];
    integrationIcon?: string;
    integrationId?: number;
    integrationName: string;
}

export const CONFIGURATION_STATUS_FILTERS: ConfigurationStatusFilterType[] = [
    'all',
    'updateAvailable',
    'enabled',
    'disabled',
];

export const CONFIGURATION_STATUS_FILTER_LABELS: Record<ConfigurationStatusFilterType, string> = {
    all: 'All',
    disabled: 'Disabled',
    enabled: 'Enabled',
    updateAvailable: 'Update available',
};

export const EMPTY_CONFIGURATION_STATUS_FILTER_MESSAGES: Record<ConfigurationStatusFilterType, string> = {
    all: 'No configurations to show.',
    disabled: 'Every configuration is enabled.',
    enabled: 'No configuration is enabled.',
    updateAvailable: 'Every configuration uses the latest published version.',
};

export const CONFIGURATION_SORT_KEYS: ConfigurationSortKeyType[] = ['name', 'lastRun', 'version'];

export const CONFIGURATION_SORT_KEY_LABELS: Record<ConfigurationSortKeyType, string> = {
    lastRun: 'Last run',
    name: 'Name',
    version: 'Version',
};

export const DEFAULT_CONFIGURATION_SORT_DIRECTIONS: Record<ConfigurationSortKeyType, SortDirectionType> = {
    lastRun: 'desc',
    name: 'asc',
    version: 'desc',
};

export const DEFAULT_CONFIGURATION_SORT: ListSortI<ConfigurationSortKeyType> = {direction: 'asc', key: 'name'};

const UNKNOWN_INTEGRATION_LABEL = 'Unknown integration';

export const getConfigurationSortDirectionLabel = (key: ConfigurationSortKeyType, direction: SortDirectionType) => {
    if (key === 'name') {
        return direction === 'asc' ? 'A to Z' : 'Z to A';
    }

    if (key === 'version') {
        return direction === 'desc' ? 'Highest first' : 'Lowest first';
    }

    return direction === 'desc' ? 'Newest first' : 'Oldest first';
};

export function getConfigurationLastExecutionDate(configuration: IntegrationInstanceConfiguration): Date | undefined {
    return (configuration.integrationInstanceConfigurationWorkflows ?? []).reduce<Date | undefined>(
        (latestExecutionDate, configurationWorkflow) => {
            const executionDate = configurationWorkflow.lastExecutionDate;

            return executionDate && (!latestExecutionDate || executionDate > latestExecutionDate)
                ? executionDate
                : latestExecutionDate;
        },
        undefined
    );
}

export function isConfigurationUpdateAvailable(
    configuration: IntegrationInstanceConfiguration,
    latestPublishedVersion?: number
): boolean {
    return (
        latestPublishedVersion !== undefined &&
        configuration.integrationVersion !== undefined &&
        latestPublishedVersion > configuration.integrationVersion
    );
}

export function matchesConfigurationStatusFilter(
    configuration: IntegrationInstanceConfiguration,
    latestPublishedVersions: Map<number, number>,
    statusFilter: ConfigurationStatusFilterType
): boolean {
    switch (statusFilter) {
        case 'disabled':
            return !configuration.enabled;
        case 'enabled':
            return !!configuration.enabled;
        case 'updateAvailable':
            return (
                configuration.integrationId !== undefined &&
                isConfigurationUpdateAvailable(configuration, latestPublishedVersions.get(configuration.integrationId))
            );
        default:
            return true;
    }
}

export function countConfigurationsByStatusFilter(
    configurations: IntegrationInstanceConfiguration[],
    latestPublishedVersions: Map<number, number>
): Record<ConfigurationStatusFilterType, number> {
    return Object.fromEntries(
        CONFIGURATION_STATUS_FILTERS.map((statusFilter) => [
            statusFilter,
            configurations.filter((configuration) =>
                matchesConfigurationStatusFilter(configuration, latestPublishedVersions, statusFilter)
            ).length,
        ])
    ) as Record<ConfigurationStatusFilterType, number>;
}

export function matchesConfigurationSearch(
    configuration: IntegrationInstanceConfiguration,
    searchText: string
): boolean {
    const normalizedSearchText = searchText.trim().toLowerCase();

    if (!normalizedSearchText) {
        return true;
    }

    return [configuration.name, configuration.integration?.name ?? ''].some((text) =>
        text.toLowerCase().includes(normalizedSearchText)
    );
}

export function sortConfigurations(
    configurations: IntegrationInstanceConfiguration[],
    sort: ListSortI<ConfigurationSortKeyType>
): IntegrationInstanceConfiguration[] {
    const directionFactor = sort.direction === 'asc' ? 1 : -1;

    const compareByKey = (
        firstConfiguration: IntegrationInstanceConfiguration,
        secondConfiguration: IntegrationInstanceConfiguration
    ) => {
        if (sort.key === 'lastRun') {
            return compareOptionalDates(
                getConfigurationLastExecutionDate(firstConfiguration),
                getConfigurationLastExecutionDate(secondConfiguration),
                sort.direction
            );
        }

        if (sort.key === 'version') {
            return (
                ((firstConfiguration.integrationVersion ?? 0) - (secondConfiguration.integrationVersion ?? 0)) *
                directionFactor
            );
        }

        return nameCollator.compare(firstConfiguration.name, secondConfiguration.name) * directionFactor;
    };

    return [...configurations].sort((firstConfiguration, secondConfiguration) => {
        const comparison = compareByKey(firstConfiguration, secondConfiguration);

        return comparison || nameCollator.compare(firstConfiguration.name, secondConfiguration.name);
    });
}

export function groupConfigurationsByIntegration(
    configurations: IntegrationInstanceConfiguration[]
): ConfigurationIntegrationGroupI[] {
    const groups = new Map<number | undefined, ConfigurationIntegrationGroupI>();

    configurations.forEach((configuration) => {
        const groupKey = configuration.integration ? configuration.integrationId : undefined;

        const group = groups.get(groupKey) ?? {
            configurations: [],
            integrationIcon: configuration.integration?.icon,
            integrationId: groupKey,
            integrationName: configuration.integration?.name ?? UNKNOWN_INTEGRATION_LABEL,
        };

        group.configurations.push(configuration);

        groups.set(groupKey, group);
    });

    return [...groups.values()].sort((firstGroup, secondGroup) => {
        if (firstGroup.integrationId === undefined) {
            return 1;
        }

        if (secondGroup.integrationId === undefined) {
            return -1;
        }

        return nameCollator.compare(firstGroup.integrationName, secondGroup.integrationName);
    });
}
