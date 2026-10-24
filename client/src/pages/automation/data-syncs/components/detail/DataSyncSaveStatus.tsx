import Button from '@/components/Button/Button';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {CircleAlertIcon, RotateCwIcon} from 'lucide-react';
import {useShallow} from 'zustand/react/shallow';

interface DataSyncSaveStatusProps {
    dataSyncId: string;
}

export default function DataSyncSaveStatus({dataSyncId}: Readonly<DataSyncSaveStatusProps>) {
    const statuses = useDataSyncSaveStateStore(
        useShallow((state) =>
            Object.values(state.targets)
                .filter((saveTarget) => saveTarget.dataSyncId === dataSyncId)
                .map((saveTarget) => saveTarget.status)
        )
    );
    const retryFailedDataSyncSaves = useDataSyncSaveStateStore((state) => state.retryFailedDataSyncSaves);

    const failed = statuses.includes('failed');

    const invalid = statuses.includes('invalid');

    if (!failed && !invalid) {
        return null;
    }

    return (
        <div className="flex items-center gap-1 text-sm text-destructive" role="status">
            <CircleAlertIcon className="size-4" />

            <span>{invalid ? 'Not saved: fix the highlighted fields' : 'Not saved'}</span>

            {failed && (
                <Button
                    icon={<RotateCwIcon />}
                    label="Retry"
                    onClick={() => retryFailedDataSyncSaves(dataSyncId)}
                    size="sm"
                    variant="ghost"
                />
            )}
        </div>
    );
}
