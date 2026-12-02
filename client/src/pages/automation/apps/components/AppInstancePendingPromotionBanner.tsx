import Button from '@/components/Button/Button';
import {Alert, AlertDescription} from '@/components/ui/alert';
import {APP_DEPLOYMENT_STATUS_LABELS} from '@/pages/automation/apps/constants';
import {
    AppInstancePromotionStatus,
    useAppInstancePromotionSourceQuery,
    useDismissAppInstancePromotionMutation,
    useDropAppInstancePendingPromotionMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {AlertTriangleIcon} from 'lucide-react';

interface AppInstancePendingPromotionBannerProps {
    appInstanceId: string;
    canManage: boolean;
}

const countLabel = (count: number, singular: string, plural: string) => `${count} ${count === 1 ? singular : plural}`;

const AppInstancePendingPromotionBanner = ({appInstanceId, canManage}: AppInstancePendingPromotionBannerProps) => {
    const queryClient = useQueryClient();

    const {data} = useAppInstancePromotionSourceQuery({appInstanceId});

    const refreshInstance = () => {
        void queryClient.invalidateQueries({queryKey: ['appInstancePromotionSource', {appInstanceId}]});
        void queryClient.invalidateQueries({queryKey: ['appInstance', {id: appInstanceId}]});
    };

    const dismissMutation = useDismissAppInstancePromotionMutation({onSuccess: refreshInstance});
    const dropMutation = useDropAppInstancePendingPromotionMutation({onSuccess: refreshInstance});

    const pendingPromotion = data?.appInstance?.pendingPromotion;

    if (!pendingPromotion) {
        return null;
    }

    const versionName = pendingPromotion.version.name;

    const pendingChangeCount = pendingPromotion.narrowings + pendingPromotion.retargets;

    const isFailed = pendingPromotion.status === AppInstancePromotionStatus.Failed;
    const isBindingsOnly = pendingPromotion.status === AppInstancePromotionStatus.BindingsOnly;
    const isDeploying = pendingPromotion.status === AppInstancePromotionStatus.Deploying;

    let message: string;

    if (isFailed) {
        message = `Promotion of version ${versionName} failed: ${pendingPromotion.reason || 'unknown reason'}.`;

        if (pendingPromotion.skipped > 0) {
            message += ` ${countLabel(pendingPromotion.skipped, 'change was', 'changes were')} skipped.`;
        }
    } else if (isBindingsOnly) {
        message = `Deploy version ${versionName} through CI to finish this promotion.`;
    } else {
        const deploymentStatus = pendingPromotion.deployment
            ? APP_DEPLOYMENT_STATUS_LABELS[pendingPromotion.deployment.status]
            : 'Starting';

        message = `Promoting version ${versionName}: ${deploymentStatus}.`;

        if (pendingChangeCount > 0) {
            message += ` ${countLabel(pendingChangeCount, 'change waits', 'changes wait')} for the deployment.`;
        }
    }

    return (
        <Alert variant={isFailed ? 'destructive' : 'warning'}>
            <AlertTriangleIcon />

            <AlertDescription>
                <div className="flex flex-wrap items-start justify-between gap-4">
                    <div className="space-y-1">
                        <p>{message}</p>

                        {pendingPromotion.warnings.length > 0 && (
                            <ul className="list-disc pl-4">
                                {pendingPromotion.warnings.map((warning) => (
                                    <li key={warning}>{warning}</li>
                                ))}
                            </ul>
                        )}
                    </div>

                    {canManage && isDeploying && (
                        <p className="text-sm text-muted-foreground">A deployment is in progress.</p>
                    )}

                    {canManage && !isFailed && !isDeploying && (
                        <Button
                            disabled={dropMutation.isPending}
                            label="Drop pending changes"
                            onClick={() => dropMutation.mutate({appInstanceId})}
                            size="sm"
                            variant="outline"
                        />
                    )}

                    {canManage && isFailed && (
                        <Button
                            disabled={dismissMutation.isPending}
                            label="Dismiss"
                            onClick={() => dismissMutation.mutate({appInstanceId, promotionId: pendingPromotion.id})}
                            size="sm"
                            variant="outline"
                        />
                    )}
                </div>
            </AlertDescription>
        </Alert>
    );
};

export default AppInstancePendingPromotionBanner;
