import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import {
    APP_DEPLOYMENT_PROVIDER_LABELS,
    APP_DEPLOYMENT_STATUS_LABELS,
    APP_DEPLOYMENT_STATUS_STYLES,
    isAppDeploymentInProgress,
} from '@/pages/automation/apps/constants';
import useAppDeployments, {AppDeploymentItemType} from '@/pages/automation/apps/hooks/useAppDeployments';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {useCancelAppReleaseMutation} from '@/shared/middleware/graphql';
import {RocketIcon, XCircleIcon} from 'lucide-react';
import {useEffect, useMemo, useRef, useState} from 'react';

const LIMIT_STEPS = [50, 100, 200];

interface AppReleasesListProps {
    appInstanceId: string;
    canDeploy?: boolean;
    recordedByHand?: boolean;
}

const formatDate = (value?: string | null) => (value ? new Date(value).toLocaleString() : '-');

const isWebUrl = (url: string) => url.startsWith('http://') || url.startsWith('https://');

const AppReleasesList = ({appInstanceId, canDeploy = false, recordedByHand = false}: AppReleasesListProps) => {
    const [cancelDeployment, setCancelDeployment] = useState<AppDeploymentItemType | undefined>();
    const [limitIndex, setLimitIndex] = useState(0);

    const wasInProgressRef = useRef(false);

    const limit = LIMIT_STEPS[limitIndex];

    const {appDeployments, error, isLoading} = useAppDeployments(appInstanceId, limit);

    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const cancelAppReleaseMutation = useCancelAppReleaseMutation({
        onSuccess: () => {
            invalidateAppDeploymentQueries();

            setCancelDeployment(undefined);
        },
    });

    const mayHaveMore = appDeployments.length === limit;
    const atMaximum = limitIndex === LIMIT_STEPS.length - 1;

    const deploymentInProgress = useMemo(
        () => appDeployments.some((appDeployment) => isAppDeploymentInProgress(appDeployment.status)),
        [appDeployments]
    );

    useEffect(() => {
        if (wasInProgressRef.current && !deploymentInProgress) {
            invalidateAppDeploymentQueries();
        }

        wasInProgressRef.current = deploymentInProgress;
    }, [deploymentInProgress, invalidateAppDeploymentQueries]);

    const empty = !isLoading && !error && appDeployments.length === 0;

    return (
        <div className="flex flex-1 flex-col space-y-4">
            {!empty && (
                <p className="flex min-h-9 items-center text-sm text-content-neutral-secondary">
                    The releases of this app, newest first.
                </p>
            )}

            <PageLoader errors={[error as Error | null]} loading={isLoading}>
                {appDeployments.length > 0 ? (
                    <Table>
                        <TableHeader>
                            <TableRow>
                                <TableHead>Version</TableHead>

                                <TableHead>Status</TableHead>

                                <TableHead>Provider</TableHead>

                                <TableHead>Started by</TableHead>

                                <TableHead>Created</TableHead>

                                <TableHead>Finished</TableHead>

                                <TableHead>URL</TableHead>

                                {canDeploy && <TableHead className="sr-only">Actions</TableHead>}
                            </TableRow>
                        </TableHeader>

                        <TableBody>
                            {appDeployments.map((appDeployment) => (
                                <TableRow key={appDeployment.id}>
                                    <TableCell className="font-medium">
                                        v{appDeployment.appVersion.projectVersion}
                                    </TableCell>

                                    <TableCell>
                                        <div className="flex flex-col gap-1">
                                            <Badge
                                                label={APP_DEPLOYMENT_STATUS_LABELS[appDeployment.status]}
                                                styleType={APP_DEPLOYMENT_STATUS_STYLES[appDeployment.status]}
                                                weight="semibold"
                                            />

                                            {appDeployment.errorMessage && (
                                                <span className="text-xs break-words whitespace-pre-wrap text-content-destructive-primary">
                                                    {appDeployment.errorMessage}
                                                </span>
                                            )}
                                        </div>
                                    </TableCell>

                                    <TableCell>{APP_DEPLOYMENT_PROVIDER_LABELS[appDeployment.provider]}</TableCell>

                                    <TableCell>{appDeployment.createdBy || '-'}</TableCell>

                                    <TableCell>{formatDate(appDeployment.createdDate)}</TableCell>

                                    <TableCell>{formatDate(appDeployment.finishedDate)}</TableCell>

                                    <TableCell>
                                        {appDeployment.url && isWebUrl(appDeployment.url) ? (
                                            <a
                                                className="text-content-brand-primary hover:underline"
                                                href={appDeployment.url}
                                                rel="noopener noreferrer"
                                                target="_blank"
                                            >
                                                {appDeployment.url}
                                            </a>
                                        ) : (
                                            appDeployment.url || '-'
                                        )}
                                    </TableCell>

                                    {canDeploy && (
                                        <TableCell className="text-right">
                                            {isAppDeploymentInProgress(appDeployment.status) && (
                                                <Button
                                                    aria-label={`Cancel the release of v${appDeployment.appVersion.projectVersion}`}
                                                    icon={<XCircleIcon />}
                                                    label="Cancel"
                                                    onClick={() => setCancelDeployment(appDeployment)}
                                                    size="sm"
                                                    variant="destructiveGhost"
                                                />
                                            )}
                                        </TableCell>
                                    )}
                                </TableRow>
                            ))}
                        </TableBody>
                    </Table>
                ) : (
                    <EmptyState
                        description={
                            recordedByHand
                                ? 'This app has no connected host, so nothing starts a release here. Record each release from CI or the command line with "bytechef automation app release record --commit <sha>".'
                                : 'A release starts when this project deployment moves to a version of the app, or when the app is switched on.'
                        }
                        icon={<RocketIcon />}
                        title="No releases yet"
                    />
                )}

                {appDeployments.length > 0 && mayHaveMore && !atMaximum && (
                    <div className="flex justify-center">
                        <Button label="Show more" onClick={() => setLimitIndex(limitIndex + 1)} variant="outline" />
                    </div>
                )}

                {appDeployments.length > 0 && mayHaveMore && atMaximum && (
                    <p className="text-center text-xs text-content-neutral-secondary">
                        Only the newest {limit} releases are shown.
                    </p>
                )}
            </PageLoader>

            {canDeploy && (
                <AlertDialog
                    cancelLabel="Keep running"
                    confirmLabel="Cancel release"
                    description={
                        cancelDeployment
                            ? `Cancel the release of version ${cancelDeployment.appVersion.projectVersion}? The hosting provider is asked to stop the build, and the version that is online stays online.`
                            : undefined
                    }
                    isPending={cancelAppReleaseMutation.isPending}
                    onCancel={() => setCancelDeployment(undefined)}
                    onConfirm={() =>
                        cancelDeployment &&
                        cancelAppReleaseMutation.mutate({appInstanceId, appReleaseId: cancelDeployment.id})
                    }
                    open={cancelDeployment !== undefined}
                    title="Cancel release?"
                />
            )}
        </div>
    );
};

export default AppReleasesList;
