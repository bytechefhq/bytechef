import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EmptyList from '@/components/EmptyList';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AppInstanceEnableSwitch from '@/pages/automation/apps/components/AppInstanceEnableSwitch';
import AppNeedsConfirmDialog from '@/pages/automation/apps/components/AppNeedsConfirmDialog';
import DeployedAppPanel from '@/pages/automation/apps/components/DeployedAppPanel';
import {APP_STATUS_LABELS} from '@/pages/automation/apps/constants';
import useAppInstanceMissingNeeds from '@/pages/automation/apps/hooks/useAppInstanceMissingNeeds';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import useProjectDeploymentApps, {
    ProjectDeploymentAppInstanceType,
    ProjectDeploymentRefI,
} from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import {describeMissingAppNeed} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {describeConfirmAgain, describeMovedTableLinks} from '@/pages/automation/apps/utils/appLinkTexts';
import {toLaunchableUrl} from '@/pages/automation/portal/utils';
import {
    AppDeploymentProviderType,
    AppDeploymentStatus,
    AppHostingTarget,
    AppStatus,
    useAppVersionsQuery,
    useRetryAppReleaseMutation,
} from '@/shared/middleware/graphql';
import {AppWindowIcon, EllipsisVerticalIcon, ExternalLinkIcon, PanelRightOpenIcon} from 'lucide-react';
import {useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

const SHORT_COMMIT_LENGTH = 7;

const OPEN_LINK_CLASS_NAME =
    'inline-flex size-9 items-center justify-center rounded-md p-2.5 text-content-neutral-primary hover:bg-surface-neutral-primary-hover focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-hidden [&_svg]:size-4';

const DEPLOYMENT_OFF_TEXT = 'Off: the deployment is off';

const RELEASE_STATUS_WORDS: Partial<Record<AppDeploymentStatus, string>> = {
    [AppDeploymentStatus.Building]: 'releasing',
    [AppDeploymentStatus.Canceled]: 'canceled',
    [AppDeploymentStatus.Failed]: 'failed',
    [AppDeploymentStatus.Queued]: 'waiting',
};

const shortCommit = (commit: string) => commit.slice(0, SHORT_COMMIT_LENGTH);

const isReleasedByHand = (appInstance: ProjectDeploymentAppInstanceType) =>
    appInstance.hostingTarget !== AppHostingTarget.Bytechef && !appInstance.deploymentConnectionId;

const isStoppedByStatus = (appInstance: ProjectDeploymentAppInstanceType) =>
    appInstance.app.status !== AppStatus.Active && appInstance.app.status !== AppStatus.Draft;

const getAppInstanceLaunchUrl = (
    appInstance: ProjectDeploymentAppInstanceType,
    projectDeployment: ProjectDeploymentRefI
) => {
    if (
        !appInstance.enabled ||
        !appInstance.inVersion ||
        !projectDeployment.enabled ||
        isStoppedByStatus(appInstance)
    ) {
        return undefined;
    }

    if (appInstance.hostingTarget === AppHostingTarget.Bytechef) {
        return `/app-viewer.html?instance=${encodeURIComponent(appInstance.id)}`;
    }

    return toLaunchableUrl(appInstance.url);
};

interface ReleaseStatusI {
    errorMessage?: string | null;
    retryable: boolean;
    text: string;
}

const getUnfinishedReleaseStatus = (appInstance: ProjectDeploymentAppInstanceType): ReleaseStatusI | undefined => {
    const latestRelease = appInstance.deployments[0];

    if (!latestRelease || latestRelease.id === appInstance.currentDeployment?.id) {
        return undefined;
    }

    const statusWord = RELEASE_STATUS_WORDS[latestRelease.status];

    if (!statusWord) {
        return undefined;
    }

    const failed = latestRelease.status === AppDeploymentStatus.Failed;

    return {
        errorMessage: failed ? latestRelease.errorMessage : undefined,
        retryable: failed,
        text: `v${latestRelease.appVersion.projectVersion} ${statusWord}`,
    };
};

const getHostedReleaseStatus = (appInstance: ProjectDeploymentAppInstanceType): ReleaseStatusI => {
    const currentRelease = appInstance.currentDeployment;
    const unfinishedReleaseStatus = getUnfinishedReleaseStatus(appInstance);

    if (!currentRelease) {
        return unfinishedReleaseStatus || {retryable: false, text: 'Not released yet'};
    }

    const onlineText = `v${currentRelease.appVersion.projectVersion} online`;

    if (!unfinishedReleaseStatus) {
        return {retryable: false, text: onlineText};
    }

    return {...unfinishedReleaseStatus, text: `${onlineText}, ${unfinishedReleaseStatus.text}`};
};

const getHandDeployStatus = (projectVersion: number, versionCommit: string | null | undefined): ReleaseStatusI => ({
    retryable: false,
    text: versionCommit
        ? `Deploy v${projectVersion} by hand: commit ${shortCommit(versionCommit)}`
        : `Deploy v${projectVersion} by hand: no commit recorded`,
});

const getManualReleaseStatus = (
    appInstance: ProjectDeploymentAppInstanceType,
    projectVersion: number,
    versionCommit: string | null | undefined
): ReleaseStatusI => {
    const currentRelease = appInstance.currentDeployment;

    if (currentRelease && currentRelease.appVersion.projectVersion === projectVersion) {
        const reportedCommit = currentRelease.gitCommitSha;

        if (
            currentRelease.provider === AppDeploymentProviderType.External &&
            reportedCommit &&
            versionCommit &&
            reportedCommit !== versionCommit
        ) {
            return {
                retryable: false,
                text: `v${projectVersion} online, but its release was recorded with commit ${shortCommit(reportedCommit)}, not ${shortCommit(versionCommit)}`,
            };
        }

        return {retryable: false, text: `v${projectVersion} online`};
    }

    return getHandDeployStatus(projectVersion, versionCommit);
};

const getPendingReleaseStatus = (
    appInstance: ProjectDeploymentAppInstanceType,
    projectVersion: number,
    versionCommit: string | null | undefined
): ReleaseStatusI | undefined => {
    if (appInstance.hostingTarget === AppHostingTarget.Bytechef) {
        return undefined;
    }

    if (!isReleasedByHand(appInstance)) {
        return getUnfinishedReleaseStatus(appInstance);
    }

    if (appInstance.currentDeployment?.appVersion.projectVersion === projectVersion) {
        return undefined;
    }

    return getHandDeployStatus(projectVersion, versionCommit);
};

interface ProjectDeploymentAppRowProps {
    appInstance: ProjectDeploymentAppInstanceType;
    canDeploy: boolean;
    canManage: boolean;
    onOpenPanel: () => void;
    projectDeployment: ProjectDeploymentRefI;
}

const ProjectDeploymentAppRow = ({
    appInstance,
    canDeploy,
    canManage,
    onOpenPanel,
    projectDeployment,
}: ProjectDeploymentAppRowProps) => {
    const [needsDialogOpen, setNeedsDialogOpen] = useState(false);

    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const missingNeeds = useAppInstanceMissingNeeds(appInstance, projectDeployment.projectVersion);

    const {data: appVersionsData} = useAppVersionsQuery(
        {appId: appInstance.app.id},
        {enabled: appInstance.inVersion && appInstance.enabled && isReleasedByHand(appInstance)}
    );

    const retryAppReleaseMutation = useRetryAppReleaseMutation({onSuccess: invalidateAppDeploymentQueries});

    const projectVersion = appInstance.projectVersion ?? projectDeployment.projectVersion;

    const hostedByByteChef = appInstance.hostingTarget === AppHostingTarget.Bytechef;
    const releasedByHand = isReleasedByHand(appInstance);

    const versionCommit = useMemo(
        () =>
            appVersionsData?.appVersions.find((appVersion) => appVersion.projectVersion === projectVersion)
                ?.gitCommitSha,
        [appVersionsData, projectVersion]
    );

    const releaseStatus = useMemo((): ReleaseStatusI => {
        if (!appInstance.inVersion) {
            return {retryable: false, text: 'Not in this version'};
        }

        if (!appInstance.enabled && missingNeeds.length > 0) {
            return {
                retryable: false,
                text: `Needs setup: ${missingNeeds.map(describeMissingAppNeed).join(', ')}`,
            };
        }

        if (!appInstance.enabled) {
            return {retryable: false, text: 'Off'};
        }

        if (isStoppedByStatus(appInstance)) {
            return {retryable: false, text: APP_STATUS_LABELS[appInstance.app.status]};
        }

        if (!projectDeployment.enabled) {
            const pendingReleaseStatus = getPendingReleaseStatus(appInstance, projectVersion ?? 0, versionCommit);

            if (!pendingReleaseStatus) {
                return {retryable: false, text: DEPLOYMENT_OFF_TEXT};
            }

            return {...pendingReleaseStatus, text: `${DEPLOYMENT_OFF_TEXT}. ${pendingReleaseStatus.text}`};
        }

        if (hostedByByteChef) {
            return {retryable: false, text: `v${projectVersion} live`};
        }

        if (releasedByHand) {
            return getManualReleaseStatus(appInstance, projectVersion ?? 0, versionCommit);
        }

        return getHostedReleaseStatus(appInstance);
    }, [
        appInstance,
        hostedByByteChef,
        missingNeeds,
        projectDeployment.enabled,
        projectVersion,
        releasedByHand,
        versionCommit,
    ]);

    const launchUrl = getAppInstanceLaunchUrl(appInstance, projectDeployment);

    const linkMoved = appInstance.enabled && appInstance.inVersion && appInstance.movedLinks.length > 0;

    return (
        <li
            aria-label={appInstance.app.name}
            className="@container flex items-center justify-between gap-x-4 rounded-md px-3 py-1 hover:bg-surface-neutral-primary-hover"
        >
            <div className="relative flex min-w-0 flex-1 items-center">
                <div className="flex w-full max-w-80 min-w-0 shrink flex-col gap-1 @lg:w-44 @lg:shrink-0 @3xl:w-80">
                    <button
                        className="line-clamp-1 min-w-0 cursor-pointer truncate text-start after:absolute after:inset-0"
                        onClick={onOpenPanel}
                        type="button"
                    >
                        <span
                            className={twMerge(
                                'text-sm font-semibold',
                                !appInstance.enabled && 'text-content-neutral-secondary'
                            )}
                        >
                            {appInstance.app.name}
                        </span>
                    </button>
                </div>

                <div className="ml-6 flex min-w-0 flex-col">
                    <span className="text-xs">{releaseStatus.text}</span>

                    {releaseStatus.errorMessage && (
                        <span className="truncate text-xs text-content-destructive-primary">
                            {releaseStatus.errorMessage}
                        </span>
                    )}

                    {linkMoved && (
                        <span className="text-xs break-words text-content-warning-primary">
                            {[
                                ...describeMovedTableLinks(appInstance.movedLinks),
                                describeConfirmAgain(appInstance.environmentId, canManage),
                            ].join(' ')}
                        </span>
                    )}
                </div>
            </div>

            <div className="flex shrink-0 items-center gap-x-4">
                {missingNeeds.length > 0 && (!linkMoved || canManage) && (
                    <Button
                        label={linkMoved ? 'Confirm again' : 'Set up'}
                        onClick={() => setNeedsDialogOpen(true)}
                        size="sm"
                        variant="outline"
                    />
                )}

                {releaseStatus.retryable && canDeploy && (
                    <Button
                        disabled={retryAppReleaseMutation.isPending}
                        label="Retry"
                        onClick={() => retryAppReleaseMutation.mutate({appInstanceId: appInstance.id})}
                        size="sm"
                        variant="outline"
                    />
                )}

                <div className="size-9 shrink-0">
                    {launchUrl && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <a
                                    aria-label="Open"
                                    className={OPEN_LINK_CLASS_NAME}
                                    href={launchUrl}
                                    rel="noopener noreferrer"
                                    target="_blank"
                                >
                                    <ExternalLinkIcon />
                                </a>
                            </TooltipTrigger>

                            <TooltipContent>Open app</TooltipContent>
                        </Tooltip>
                    )}
                </div>

                <AppInstanceEnableSwitch
                    appInstance={appInstance}
                    canDeploy={canDeploy}
                    hasMissingNeeds={missingNeeds.length > 0}
                />

                <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                        <Button
                            aria-label="More App Actions"
                            icon={<EllipsisVerticalIcon />}
                            size="icon"
                            variant="ghost"
                        />
                    </DropdownMenuTrigger>

                    <DropdownMenuContent align="end">
                        <DropdownMenuItem icon={<PanelRightOpenIcon />} label="Details" onClick={onOpenPanel} />
                    </DropdownMenuContent>
                </DropdownMenu>
            </div>

            {needsDialogOpen && projectVersion !== undefined && (
                <AppNeedsConfirmDialog
                    appInstance={appInstance}
                    canManage={canManage}
                    missingNeeds={missingNeeds}
                    onOpenChange={setNeedsDialogOpen}
                    projectId={projectDeployment.projectId}
                    projectVersion={projectVersion}
                />
            )}
        </li>
    );
};

interface ProjectDeploymentAppsProps {
    projectDeployment: ProjectDeploymentRefI;
    title?: string;
}

const ProjectDeploymentApps = ({projectDeployment, title}: ProjectDeploymentAppsProps) => {
    const [panelAppInstanceId, setPanelAppInstanceId] = useState<string | undefined>();

    const {appInstances, appsEnabled, canDeploy, canManage, error, isLoading} =
        useProjectDeploymentApps(projectDeployment);

    const panelAppInstance = appInstances.find((appInstance) => appInstance.id === panelAppInstanceId);

    if (!appsEnabled || (title && !error && appInstances.length === 0)) {
        return null;
    }

    const content = (
        <>
            {error && (
                <p className="px-3 py-2 text-sm text-content-destructive-primary" role="alert">
                    The apps of this deployment could not be loaded.
                </p>
            )}

            {!error && !isLoading && appInstances.length === 0 && (
                <div className="flex justify-center py-8">
                    <EmptyList
                        icon={<AppWindowIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="Apps of the project appear here once a version that has them is deployed."
                        title="No Apps"
                    />
                </div>
            )}

            {appInstances.length > 0 && (
                <ul className="divide-y divide-stroke-neutral-primary">
                    {appInstances.map((appInstance) => (
                        <ProjectDeploymentAppRow
                            appInstance={appInstance}
                            canDeploy={canDeploy}
                            canManage={canManage}
                            key={appInstance.id}
                            onOpenPanel={() => setPanelAppInstanceId(appInstance.id)}
                            projectDeployment={projectDeployment}
                        />
                    ))}
                </ul>
            )}

            {panelAppInstance && (
                <DeployedAppPanel
                    appInstance={panelAppInstance}
                    canDeploy={canDeploy}
                    canManage={canManage}
                    onOpenChange={(open) => !open && setPanelAppInstanceId(undefined)}
                    open
                    projectVersion={projectDeployment.projectVersion}
                />
            )}
        </>
    );

    if (!title) {
        return content;
    }

    return (
        <section aria-label={title}>
            <h3 className="flex justify-start pt-3 pl-3 text-sm heading-tertiary">{title}</h3>

            {content}
        </section>
    );
};

export default ProjectDeploymentApps;
