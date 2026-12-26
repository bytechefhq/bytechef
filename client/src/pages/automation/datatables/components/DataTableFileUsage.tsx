import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useDataTableFileStorageUsageQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

const UNITS = ['B', 'KB', 'MB', 'GB', 'TB'];

const roundToOneDecimal = (value: number) => Number(value.toFixed(1));

const formatUsedBytes = (bytes: number) => {
    let unitIndex = 0;
    let value = bytes;

    while (roundToOneDecimal(value) >= 1_024 && unitIndex < UNITS.length - 1) {
        value /= 1_024;
        unitIndex += 1;
    }

    return `${roundToOneDecimal(value)} ${UNITS[unitIndex]}`;
};

const DataTableFileUsage = () => {
    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data} = useDataTableFileStorageUsageQuery(
        {environmentId: String(environmentId), workspaceId: String(workspaceId)},
        {enabled: workspaceId != null, refetchOnMount: 'always'}
    );

    const fileStorageUsage = data?.dataTableFileStorageUsage;
    const usedBytes = Number(fileStorageUsage?.usedBytes ?? 0);

    if (!fileStorageUsage || usedBytes <= 0) {
        return null;
    }

    const limitText = fileStorageUsage.unlimited ? '' : ` of ${formatUsedBytes(Number(fileStorageUsage.limitBytes))}`;

    return (
        <p className="w-full px-4 py-2 text-sm text-content-neutral-secondary 3xl:mx-auto 3xl:w-4/5">
            {`Files: ${formatUsedBytes(usedBytes)}${limitText} used`}
        </p>
    );
};

export default DataTableFileUsage;
