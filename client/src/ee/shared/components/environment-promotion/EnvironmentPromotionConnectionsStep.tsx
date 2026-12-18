import {Alert, AlertDescription, AlertTitle} from '@/components/ui/alert';
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {AlertTriangleIcon} from 'lucide-react';

import EnvironmentPromotionConnectionRow from './EnvironmentPromotionConnectionRow';
import {EnvironmentPromotionPreviewType} from './hooks/useEnvironmentPromotionDialog';

export interface EnvironmentPromotionConnectionsStepProps {
    mappings: Record<string, string | undefined>;
    onTargetConnectionIdChange: (sourceConnectionId: string, targetConnectionId: string | undefined) => void;
    preview: EnvironmentPromotionPreviewType;
    unresolvedConnectionCount: number;
}

const getUnresolvedConnectionsDescription = (
    preview: EnvironmentPromotionPreviewType,
    unresolvedConnectionCount: number
): string => {
    const willCreateTarget = preview.existingTargetId == null;

    if (preview.resourceType === PromotionResourceType.AutomationConfiguration) {
        return willCreateTarget
            ? `${unresolvedConnectionCount} connection(s) are unresolved; bind them in the new target before enabling it.`
            : `${unresolvedConnectionCount} connection(s) are unresolved, so the affected nodes in the existing target are published without a connection.`;
    }

    const workflowsDescription = willCreateTarget
        ? `${unresolvedConnectionCount} connection(s) are unresolved. Workflows that need one are added disabled; bind it in the new target, then enable them.`
        : `${unresolvedConnectionCount} connection(s) are unresolved. Workflows that need one are disabled in the existing target; bind it there, then enable them.`;

    return preview.resourceType === PromotionResourceType.McpServer
        ? `${workflowsDescription} Components that need one are saved without a connection.`
        : workflowsDescription;
};

const EnvironmentPromotionConnectionsStep = ({
    mappings,
    onTargetConnectionIdChange,
    preview,
    unresolvedConnectionCount,
}: EnvironmentPromotionConnectionsStepProps) => {
    return (
        <div className="space-y-3">
            {unresolvedConnectionCount > 0 && (
                <Alert variant="warning">
                    <AlertTriangleIcon />

                    <AlertTitle>Unbound connections</AlertTitle>

                    <AlertDescription>
                        {getUnresolvedConnectionsDescription(preview, unresolvedConnectionCount)}
                    </AlertDescription>
                </Alert>
            )}

            <fieldset className="space-y-1 border-0">
                <legend className="text-sm font-medium">Connections</legend>

                {preview.connections.map((connection) => (
                    <EnvironmentPromotionConnectionRow
                        connection={connection}
                        key={connection.sourceConnectionId}
                        onTargetConnectionIdChange={onTargetConnectionIdChange}
                        targetConnectionId={mappings[connection.sourceConnectionId]}
                    />
                ))}
            </fieldset>
        </div>
    );
};

export default EnvironmentPromotionConnectionsStep;
