import Button from '@/components/Button/Button';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Alert, AlertDescription} from '@/components/ui/alert';
import {
    useAppInstancePromotionSourceQuery,
    useAppInstancePromotionTargetsQuery,
    useAppInstanceVersionsQuery,
    useLinkAppInstancePromotionTargetMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {AlertTriangleIcon} from 'lucide-react';
import {useEffect, useMemo, useState} from 'react';
import {Link} from 'react-router-dom';

const VERSION_LIMIT = 50;

interface AppInstancePromotionTargetExtensionProps {
    appInstanceId: string;
    onParametersChange: (parameters: Record<string, string>) => void;
    targetEnvironmentId: string | undefined;
}

const AppInstancePromotionTargetExtension = ({
    appInstanceId,
    onParametersChange,
    targetEnvironmentId,
}: AppInstancePromotionTargetExtensionProps) => {
    const [selectedTargetInstanceId, setSelectedTargetInstanceId] = useState<string | undefined>();
    const [selectedVersionId, setSelectedVersionId] = useState<string | undefined>();

    const queryClient = useQueryClient();

    const {data: sourceData} = useAppInstancePromotionSourceQuery({appInstanceId});

    const {data: versionsData, isLoading: isVersionsLoading} = useAppInstanceVersionsQuery({
        appInstanceId,
        limit: VERSION_LIMIT,
    });

    const {data: targetsData} = useAppInstancePromotionTargetsQuery(
        {sourceInstanceId: appInstanceId, targetEnvironmentId: targetEnvironmentId ?? ''},
        {enabled: !!targetEnvironmentId}
    );

    const linkMutation = useLinkAppInstancePromotionTargetMutation({
        onSuccess: () => {
            setSelectedTargetInstanceId(undefined);

            void queryClient.invalidateQueries({queryKey: ['appInstancePromotionSource']});
            void queryClient.invalidateQueries({queryKey: ['appInstancePromotionTargets']});
            void queryClient.invalidateQueries({queryKey: ['environmentPromotionPreview']});
        },
    });

    const appVersions = useMemo(() => versionsData?.appInstanceVersions ?? [], [versionsData?.appInstanceVersions]);

    const linkedCounterpart = sourceData?.appInstance?.linkedInstances.find(
        (linkedInstance) => linkedInstance.environmentId === targetEnvironmentId
    );

    const linkableInstances = targetsData?.appInstancePromotionTargets ?? [];

    const currentVersionId = sourceData?.appInstance?.currentDeployment?.appVersion.id;

    const isSourceKnown = !!sourceData?.appInstance;

    const appVersionId = isSourceKnown
        ? selectedVersionId || currentVersionId || (isVersionsLoading ? undefined : appVersions[0]?.id)
        : undefined;

    useEffect(() => {
        if (appVersionId) {
            onParametersChange({appVersionId});
        }
    }, [appVersionId, onParametersChange]);

    return (
        <div className="space-y-4">
            <div className="space-y-2">
                {linkedCounterpart ? (
                    <div className="space-y-1">
                        <span className="text-sm font-medium">Linked instance</span>

                        <p className="text-sm">{linkedCounterpart.name}</p>
                    </div>
                ) : (
                    <div className="space-y-3">
                        <fieldset className="space-y-2 border-0">
                            <legend className="text-sm font-medium">Link an existing instance</legend>

                            {linkableInstances.length > 0 ? (
                                <div className="flex items-center gap-2">
                                    <Select
                                        onValueChange={setSelectedTargetInstanceId}
                                        value={selectedTargetInstanceId}
                                    >
                                        <SelectTrigger aria-label="Instance to link" className="flex-1">
                                            <SelectValue placeholder="Choose an instance..." />
                                        </SelectTrigger>

                                        <SelectContent>
                                            {linkableInstances.map((linkableInstance) => (
                                                <SelectItem key={linkableInstance.id} value={linkableInstance.id}>
                                                    {linkableInstance.name}
                                                </SelectItem>
                                            ))}
                                        </SelectContent>
                                    </Select>

                                    <Button
                                        disabled={!selectedTargetInstanceId || linkMutation.isPending}
                                        label="Link instance"
                                        onClick={() =>
                                            selectedTargetInstanceId &&
                                            linkMutation.mutate({
                                                sourceInstanceId: appInstanceId,
                                                targetInstanceId: selectedTargetInstanceId,
                                            })
                                        }
                                        variant="outline"
                                    />
                                </div>
                            ) : (
                                <p className="text-sm text-content-neutral-secondary">
                                    No instance in this environment can be linked.
                                </p>
                            )}
                        </fieldset>

                        <div className="space-y-1">
                            <span className="text-sm font-medium">Create a new instance</span>

                            <p className="text-sm text-content-neutral-secondary">
                                Without a link, promoting creates a new suspended instance in the target environment.
                            </p>
                        </div>
                    </div>
                )}
            </div>

            {!isVersionsLoading && appVersions.length === 0 ? (
                <Alert variant="warning">
                    <AlertTriangleIcon />

                    <AlertDescription>
                        <span className="mr-1">
                            A version is required to promote this instance, and this app has none yet.
                        </span>

                        <Link className="underline" to={`/automation/apps/instances/${appInstanceId}`}>
                            Create a version
                        </Link>
                    </AlertDescription>
                </Alert>
            ) : (
                <div className="space-y-2">
                    <span className="text-sm font-medium">Version to deploy</span>

                    <Select onValueChange={setSelectedVersionId} value={appVersionId}>
                        <SelectTrigger aria-label="Version to deploy">
                            <SelectValue placeholder="Choose a version..." />
                        </SelectTrigger>

                        <SelectContent>
                            {appVersions.map((appVersion) => (
                                <SelectItem key={appVersion.id} value={appVersion.id}>
                                    {appVersion.name}
                                </SelectItem>
                            ))}
                        </SelectContent>
                    </Select>
                </div>
            )}
        </div>
    );
};

export default AppInstancePromotionTargetExtension;
