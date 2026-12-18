import Badge from '@/components/Badge/Badge';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select';

import {
    EnvironmentPromotionPreviewConnectionType,
    KEEP_EXISTING_CONNECTIONS_VALUE,
    hasSeveralExistingTargetConnections,
} from './hooks/useEnvironmentPromotionDialog';

export const UNRESOLVED_CONNECTION_VALUE = 'UNRESOLVED';

export interface EnvironmentPromotionConnectionRowProps {
    connection: EnvironmentPromotionPreviewConnectionType;
    onTargetConnectionIdChange: (sourceConnectionId: string, targetConnectionId: string | undefined) => void;
    targetConnectionId: string | undefined;
}

const EnvironmentPromotionConnectionRow = ({
    connection,
    onTargetConnectionIdChange,
    targetConnectionId,
}: EnvironmentPromotionConnectionRowProps) => {
    const canKeepExistingConnections = hasSeveralExistingTargetConnections(connection);

    return (
        <div className="flex items-center justify-between gap-4 border-b py-3 last:border-b-0">
            <div className="flex min-w-0 flex-1 flex-col gap-1">
                <span className="text-sm font-medium">{connection.sourceConnectionName}</span>

                <span className="text-xs text-content-neutral-secondary">{connection.componentName}</span>

                {connection.usedBy.length > 0 && (
                    <div className="flex flex-wrap gap-1">
                        {connection.usedBy.map((usedByName) => (
                            <Badge
                                className="max-w-full break-all whitespace-normal"
                                key={usedByName}
                                label={usedByName}
                                styleType="secondary-outline"
                            />
                        ))}
                    </div>
                )}
            </div>

            <Select
                onValueChange={(value) =>
                    onTargetConnectionIdChange(
                        connection.sourceConnectionId,
                        value === UNRESOLVED_CONNECTION_VALUE ? undefined : value
                    )
                }
                value={targetConnectionId ?? UNRESOLVED_CONNECTION_VALUE}
            >
                <SelectTrigger
                    aria-label={`Target connection for ${connection.sourceConnectionName}`}
                    className="w-64 shrink-0"
                >
                    <SelectValue placeholder="Choose connection..." />
                </SelectTrigger>

                <SelectContent>
                    {connection.suggestedTargetConnectionId == null && !canKeepExistingConnections && (
                        <SelectItem value={UNRESOLVED_CONNECTION_VALUE}>Unresolved</SelectItem>
                    )}

                    {canKeepExistingConnections && (
                        <SelectItem value={KEEP_EXISTING_CONNECTIONS_VALUE}>
                            {`Keep current connections (${connection.existingTargetConnectionIds.length})`}
                        </SelectItem>
                    )}

                    {connection.targetCandidates.map((targetCandidate) => (
                        <SelectItem key={targetCandidate.connectionId} value={targetCandidate.connectionId}>
                            {targetCandidate.name}
                        </SelectItem>
                    ))}
                </SelectContent>
            </Select>
        </div>
    );
};

export default EnvironmentPromotionConnectionRow;
