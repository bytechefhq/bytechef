import EnvironmentPromotionDialog from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog';
import AppInstancePromotionTargetExtension from '@/pages/automation/apps/components/AppInstancePromotionTargetExtension';
import {AppInstance, PromotionResourceType} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface AppInstancePromotionDialogProps {
    appInstance: Pick<AppInstance, 'environmentId' | 'id' | 'name'>;
    onClose: () => void;
}

const AppInstancePromotionDialog = ({appInstance, onClose}: AppInstancePromotionDialogProps) => {
    const queryClient = useQueryClient();

    return (
        <EnvironmentPromotionDialog
            onClose={onClose}
            onPromoted={({targetId}) => {
                void queryClient.invalidateQueries({queryKey: ['app']});
                void queryClient.invalidateQueries({queryKey: ['appInstance', {id: targetId}]});
                void queryClient.invalidateQueries({queryKey: ['appInstance', {id: appInstance.id}]});
                void queryClient.invalidateQueries({
                    queryKey: ['appInstancePromotionSource', {appInstanceId: targetId}],
                });
                void queryClient.invalidateQueries({
                    queryKey: ['appInstancePromotionSource', {appInstanceId: appInstance.id}],
                });
                void queryClient.invalidateQueries({queryKey: ['apps']});
            }}
            resourceType={PromotionResourceType.AppInstance}
            sourceEnvironmentId={+appInstance.environmentId}
            sourceId={appInstance.id}
            sourceName={appInstance.name}
            targetListPath="/automation/apps/instances"
            targetStepExtension={({onParametersChange, targetEnvironmentId}) => (
                <AppInstancePromotionTargetExtension
                    appInstanceId={appInstance.id}
                    onParametersChange={onParametersChange}
                    targetEnvironmentId={targetEnvironmentId}
                />
            )}
        />
    );
};

export default AppInstancePromotionDialog;
