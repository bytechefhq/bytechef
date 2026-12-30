import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import AppAgentAbilities from '@/pages/automation/apps/components/AppAgentAbilities';
import AppInstanceConfigurationDialog from '@/pages/automation/apps/components/AppInstanceConfigurationDialog';
import AppInstanceDeploymentSettingsDialog from '@/pages/automation/apps/components/AppInstanceDeploymentSettingsDialog';
import AppInstanceDialog from '@/pages/automation/apps/components/AppInstanceDialog';
import AppInstanceEnableSwitch from '@/pages/automation/apps/components/AppInstanceEnableSwitch';
import AppInstanceShareDialog from '@/pages/automation/apps/components/AppInstanceShareDialog';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import AppReleasesList from '@/pages/automation/apps/components/AppReleasesList';
import AppRotateKeyDialog from '@/pages/automation/apps/components/AppRotateKeyDialog';
import {APP_USER_AUTH_MODE_LABELS, HOSTING_TARGET_LABELS} from '@/pages/automation/apps/constants';
import useAppAgents from '@/pages/automation/apps/hooks/useAppAgents';
import useAppInstanceMissingNeeds from '@/pages/automation/apps/hooks/useAppInstanceMissingNeeds';
import useAppNeedListScopes from '@/pages/automation/apps/hooks/useAppNeedListScopes';
import useAppWorkflowNames from '@/pages/automation/apps/hooks/useAppWorkflowNames';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {ProjectDeploymentAppInstanceType} from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import {fromConfirmedAppNeed, getUsedNeeds} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {
    AppLinkTextI,
    describeConfirmAgain,
    describeMovedLinks,
    getTableLinkTexts,
    toDistinctTexts,
} from '@/pages/automation/apps/utils/appLinkTexts';
import {
    AppAgentNeedType,
    AppTableNeedType,
    AppWorkflowNeedType,
    describeAppNeed,
} from '@/pages/automation/apps/utils/appNeeds';
import {
    TABLE_VISITORS_LABEL,
    getUsedTableVisitorTexts,
    toTableVisitorContext,
} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import {
    AppConfirmedNeedsFieldsFragment,
    AppConfirmedNeedsQuery,
    AppHostingTarget,
    AppNeedKind,
    useAppConfirmedNeedsQuery,
    useDataTablesQuery,
    useDeleteDormantAppMutation,
    useWithdrawAppNeedMutation,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {ReactNode, useMemo, useState} from 'react';

const RUN_NEED_KINDS = [AppNeedKind.Agent, AppNeedKind.Workflow];

type ConfirmedNeedType = AppConfirmedNeedsFieldsFragment['needs'][number];

const hasConfirmedKind = (confirmedNeedsData: AppConfirmedNeedsQuery | undefined, kind: AppNeedKind) =>
    (confirmedNeedsData?.appConfirmedNeeds.needs ?? []).some((confirmedNeed) => confirmedNeed.kind === kind);

const getWithdrawDescription = (confirmedNeed?: ConfirmedNeedType) => {
    if (!confirmedNeed?.usedByLiveVersion) {
        return 'The live version does not use it. A later version that needs it asks for it again.';
    }

    if (confirmedNeed.coveredByOtherRow) {
        return 'Another confirmed need covers what the live version uses, so its calls keep working. A version that needs exactly this one asks for it again.';
    }

    return 'The live version uses it, so its calls that need it fail at once. A version that needs it asks for it again.';
};

type PanelDialogType = 'configure' | 'delete' | 'deploymentSettings' | 'edit' | 'rotate' | 'share';

const VISIBILITY_DESCRIPTIONS: Record<string, string> = {
    ORGANIZATION: 'Everyone in the organization',
    PRIVATE: 'Only the people it is shared with',
    WORKSPACE: 'Everyone in the workspace',
};

interface PanelSectionProps {
    action?: ReactNode;
    children: ReactNode;
    title: string;
}

const PanelSection = ({action, children, title}: PanelSectionProps) => (
    <section aria-label={title} className="space-y-1 border-b border-b-border/50 py-3 last:border-b-0">
        <div className="flex items-center justify-between gap-2">
            <h3 className="text-sm font-semibold">{title}</h3>

            {action}
        </div>

        <div className="text-sm text-content-neutral-secondary">{children}</div>
    </section>
);

interface DeployedAppPanelProps {
    appInstance: ProjectDeploymentAppInstanceType;
    canDeploy: boolean;
    canManage: boolean;
    onOpenChange: (open: boolean) => void;
    open: boolean;
    projectVersion?: number;
}

const DeployedAppPanel = ({
    appInstance,
    canDeploy,
    canManage,
    onOpenChange,
    open,
    projectVersion,
}: DeployedAppPanelProps) => {
    const [openDialog, setOpenDialog] = useState<PanelDialogType | undefined>();
    const [withdrawnNeed, setWithdrawnNeed] = useState<ConfirmedNeedType | undefined>();

    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const listScopes = useAppNeedListScopes(appInstance);

    const missingNeeds = useAppInstanceMissingNeeds(appInstance, projectVersion);

    const {data: confirmedNeedsData, error: confirmedNeedsError} = useAppConfirmedNeedsQuery({
        appInstanceId: appInstance.id,
    });

    const runsWorkflows =
        hasConfirmedKind(confirmedNeedsData, AppNeedKind.Agent) ||
        hasConfirmedKind(confirmedNeedsData, AppNeedKind.Workflow);

    const {
        appAgents,
        failed: agentsFailed,
        getAbilities,
    } = useAppAgents({appInstanceId: appInstance.id, enabled: runsWorkflows});

    const {workflowLabel} = useAppWorkflowNames(
        appInstance.workspaceId,
        listScopes.projects && runsWorkflows,
        appAgents
    );

    const {data: dataTablesData} = useDataTablesQuery(
        {environmentId: appInstance.environmentId, workspaceId: appInstance.workspaceId},
        {enabled: listScopes.tables && hasConfirmedKind(confirmedNeedsData, AppNeedKind.Table)}
    );

    const {data: projectDeployments} = useGetWorkspaceProjectDeploymentsQuery(
        {environmentId: Number(appInstance.environmentId), id: Number(appInstance.workspaceId)},
        listScopes.projectDeployments && runsWorkflows
    );

    const {data: connections} = useGetWorkspaceConnectionsQuery(
        {environmentId: Number(appInstance.environmentId), id: Number(appInstance.workspaceId)},
        listScopes.connections && hasConfirmedKind(confirmedNeedsData, AppNeedKind.Connection)
    );

    const {data: apiCollections} = useGetApiCollectionsQuery(
        {environmentId: Number(appInstance.environmentId), id: Number(appInstance.workspaceId)},
        listScopes.apiCollections && hasConfirmedKind(confirmedNeedsData, AppNeedKind.ApiCollection)
    );

    const withdrawAppNeedMutation = useWithdrawAppNeedMutation({
        onSuccess: () => {
            invalidateAppDeploymentQueries();

            setWithdrawnNeed(undefined);
        },
    });

    const deleteDormantAppMutation = useDeleteDormantAppMutation({
        onSuccess: () => {
            invalidateAppDeploymentQueries();

            setOpenDialog(undefined);

            onOpenChange(false);
        },
    });

    const hostedByByteChef = appInstance.hostingTarget === AppHostingTarget.Bytechef;

    const confirmedNeeds = useMemo(() => confirmedNeedsData?.appConfirmedNeeds.needs ?? [], [confirmedNeedsData]);

    const getFillingName = (confirmedNeed: ConfirmedNeedType) => {
        if (!confirmedNeed.fillingId) {
            return RUN_NEED_KINDS.includes(confirmedNeed.kind) ? 'this deployment' : undefined;
        }

        if (confirmedNeed.kind === AppNeedKind.Table) {
            return dataTablesData?.dataTables.find((dataTable) => dataTable.id === confirmedNeed.fillingId)?.baseName;
        }

        if (RUN_NEED_KINDS.includes(confirmedNeed.kind)) {
            return (projectDeployments ?? []).find(
                (projectDeployment) => String(projectDeployment.id) === confirmedNeed.fillingId
            )?.name;
        }

        if (confirmedNeed.kind === AppNeedKind.Connection) {
            return (connections ?? []).find((connection) => String(connection.id) === confirmedNeed.fillingId)?.name;
        }

        return (apiCollections ?? []).find((apiCollection) => String(apiCollection.id) === confirmedNeed.fillingId)
            ?.name;
    };

    const getLinkTexts = (confirmedNeed: ConfirmedNeedType, tableNeeds: AppTableNeedType[]): AppLinkTextI[] => {
        const {movedLinkColumns, usedByLiveVersion} = confirmedNeed;

        return [
            ...describeMovedLinks(movedLinkColumns),
            ...(movedLinkColumns.length > 0 && usedByLiveVersion
                ? [{text: describeConfirmAgain(appInstance.environmentId, canManage), warning: true}]
                : []),
            ...toDistinctTexts(
                tableNeeds.flatMap((tableNeed) => getTableLinkTexts(tableNeed, movedLinkColumns, !hostedByByteChef))
            ),
        ];
    };

    const describeConfirmedNeed = (confirmedNeed: ConfirmedNeedType) => {
        const {group, need} = fromConfirmedAppNeed(confirmedNeed.kind, confirmedNeed.need);

        const tableNeeds =
            group === 'tables'
                ? (hostedByByteChef ? [confirmedNeed.need] : getUsedNeeds(confirmedNeed)).map(
                      (usedNeed) => fromConfirmedAppNeed(confirmedNeed.kind, usedNeed).need as AppTableNeedType
                  )
                : [];

        const [title, ...details] = describeAppNeed(group, need, {workflowLabel}).map(toVisibleName);

        return {
            abilities:
                group === 'agents' || group === 'workflows'
                    ? getAbilities(need as AppAgentNeedType | AppWorkflowNeedType)
                    : undefined,
            agentFailed: group === 'agents' && agentsFailed,
            details,
            linkTexts: group === 'tables' ? getLinkTexts(confirmedNeed, tableNeeds) : [],
            title,
            visitorTexts: getUsedTableVisitorTexts(tableNeeds, toTableVisitorContext(appInstance)),
        };
    };

    const closeDialog = (nextOpen: boolean) => {
        if (!nextOpen) {
            setOpenDialog(undefined);
        }
    };

    const address = hostedByByteChef ? `/app-viewer.html?instance=${appInstance.id}` : appInstance.url;

    return (
        <Sheet onOpenChange={onOpenChange} open={open}>
            <SheetContent
                className="flex w-[min(720px,95vw)] flex-col gap-0 overflow-y-auto p-0 sm:max-w-[95vw]"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <header className="flex items-center justify-between gap-3 border-b border-b-border/50 p-4">
                    <div className="flex items-center gap-3">
                        <AppInstanceEnableSwitch
                            appInstance={appInstance}
                            canDeploy={canDeploy}
                            hasMissingNeeds={missingNeeds.length > 0}
                        />

                        <SheetTitle>{appInstance.app.name}</SheetTitle>
                    </div>

                    <div className="flex items-center gap-2">
                        {!appInstance.inVersion && canManage && (
                            <Button
                                label="Delete"
                                onClick={() => setOpenDialog('delete')}
                                size="sm"
                                variant="destructiveGhost"
                            />
                        )}

                        <SheetCloseButton />
                    </div>
                </header>

                <div className="flex flex-col px-4">
                    <PanelSection
                        action={
                            canManage &&
                            appInstance.inVersion && (
                                <Button
                                    aria-label="Edit address and sign-in"
                                    label="Edit"
                                    onClick={() => setOpenDialog('edit')}
                                    size="sm"
                                    variant="outline"
                                />
                            )
                        }
                        title="Address"
                    >
                        <p>{address || 'No address set.'}</p>

                        <p>{`Hosted by ${HOSTING_TARGET_LABELS[appInstance.hostingTarget]}`}</p>
                    </PanelSection>

                    {!hostedByByteChef && (
                        <PanelSection
                            action={
                                canManage &&
                                appInstance.inVersion && (
                                    <Button
                                        label="Rotate key"
                                        onClick={() => setOpenDialog('rotate')}
                                        size="sm"
                                        variant="outline"
                                    />
                                )
                            }
                            title="Key"
                        >
                            {appInstance.secretKeyHint
                                ? `The key ends in ${appInstance.secretKeyHint}.`
                                : 'The app has no key yet.'}
                        </PanelSection>
                    )}

                    <PanelSection title="Sign-in">{APP_USER_AUTH_MODE_LABELS[appInstance.userAuthMode]}</PanelSection>

                    <PanelSection
                        action={
                            canManage && (
                                <Button
                                    label="Share"
                                    onClick={() => setOpenDialog('share')}
                                    size="sm"
                                    variant="outline"
                                />
                            )
                        }
                        title="Sharing"
                    >
                        {VISIBILITY_DESCRIPTIONS[appInstance.visibility] || appInstance.visibility}
                    </PanelSection>

                    <PanelSection
                        action={
                            canManage && (
                                <Button
                                    label="Configure"
                                    onClick={() => setOpenDialog('configure')}
                                    size="sm"
                                    variant="outline"
                                />
                            )
                        }
                        title="Configuration"
                    >
                        {canManage
                            ? 'Values the app reads at run time in this deployment.'
                            : 'Values the app reads at run time in this deployment. Only someone who may manage apps here can change them.'}
                    </PanelSection>

                    {!hostedByByteChef && canManage && (
                        <PanelSection
                            action={
                                <Button
                                    label="Deployment settings"
                                    onClick={() => setOpenDialog('deploymentSettings')}
                                    size="sm"
                                    variant="outline"
                                />
                            }
                            title="Hosting"
                        >
                            {appInstance.deploymentConnectionId
                                ? 'Releases go to the connected host.'
                                : 'No host is connected, so each version is deployed by hand.'}
                        </PanelSection>
                    )}

                    <PanelSection title="Confirmed needs">
                        {!!confirmedNeedsError && (
                            <p className="text-content-destructive-primary" role="alert">
                                The confirmed needs could not be loaded.
                            </p>
                        )}

                        {!confirmedNeedsError && confirmedNeeds.length === 0 && <p>Nothing is confirmed yet.</p>}

                        {confirmedNeeds.length > 0 && (
                            <ul className="space-y-2">
                                {confirmedNeeds.map((confirmedNeed) => {
                                    const {abilities, agentFailed, details, linkTexts, title, visitorTexts} =
                                        describeConfirmedNeed(confirmedNeed);
                                    const fillingName = getFillingName(confirmedNeed);

                                    return (
                                        <li
                                            aria-label={title}
                                            className="flex items-start justify-between gap-3"
                                            key={`${confirmedNeed.kind}:${confirmedNeed.key}:${confirmedNeed.needHash}`}
                                        >
                                            <div className="flex min-w-0 flex-col">
                                                <bdi className="font-medium break-words text-content-neutral-primary">
                                                    {title}
                                                </bdi>

                                                <bdi className="text-xs break-words">
                                                    {`Key: ${toVisibleName(confirmedNeed.key)}`}
                                                </bdi>

                                                {details.map((detail, index) => (
                                                    <bdi className="text-xs break-words" key={`${index}:${detail}`}>
                                                        {detail}
                                                    </bdi>
                                                ))}

                                                <AppLinkTexts ariaLabel={TABLE_VISITORS_LABEL} texts={visitorTexts} />

                                                <AppLinkTexts texts={linkTexts} />

                                                <AppAgentAbilities abilities={abilities} failed={agentFailed} />

                                                <span className="text-xs">
                                                    {fillingName ? `Filled with ${fillingName}` : 'Filled'}
                                                </span>

                                                {!confirmedNeed.usedByLiveVersion && (
                                                    <span className="text-xs text-content-warning-primary">
                                                        Not used by the live version
                                                    </span>
                                                )}
                                            </div>

                                            {canManage && (
                                                <Button
                                                    label="Withdraw"
                                                    onClick={() => setWithdrawnNeed(confirmedNeed)}
                                                    size="sm"
                                                    variant="outline"
                                                />
                                            )}
                                        </li>
                                    );
                                })}
                            </ul>
                        )}
                    </PanelSection>

                    <section aria-label="Releases" className="space-y-2 py-3">
                        <h3 className="text-sm font-semibold">Releases</h3>

                        <AppReleasesList
                            appInstanceId={appInstance.id}
                            canDeploy={canDeploy}
                            recordedByHand={!hostedByByteChef && !appInstance.deploymentConnectionId}
                        />
                    </section>
                </div>

                {openDialog === 'edit' && (
                    <AppInstanceDialog appInstance={appInstance} onOpenChange={closeDialog} open />
                )}

                {openDialog === 'rotate' && (
                    <AppRotateKeyDialog
                        appInstance={{id: appInstance.id, name: appInstance.app.name}}
                        onClose={() => setOpenDialog(undefined)}
                        open
                    />
                )}

                {openDialog === 'share' && (
                    <AppInstanceShareDialog
                        appInstance={{...appInstance, name: appInstance.app.name}}
                        onOpenChange={closeDialog}
                        open
                    />
                )}

                {openDialog === 'configure' && (
                    <AppInstanceConfigurationDialog
                        appInstance={{id: appInstance.id, name: appInstance.app.name}}
                        onOpenChange={closeDialog}
                        open
                    />
                )}

                {openDialog === 'deploymentSettings' && (
                    <AppInstanceDeploymentSettingsDialog
                        appInstance={{id: appInstance.id, name: appInstance.app.name}}
                        onOpenChange={closeDialog}
                        open
                    />
                )}

                <AlertDialog
                    confirmLabel="Withdraw need"
                    description={getWithdrawDescription(withdrawnNeed)}
                    isPending={withdrawAppNeedMutation.isPending}
                    onCancel={() => setWithdrawnNeed(undefined)}
                    onConfirm={() =>
                        withdrawnNeed &&
                        withdrawAppNeedMutation.mutate({
                            appInstanceId: appInstance.id,
                            key: withdrawnNeed.key,
                            kind: withdrawnNeed.kind,
                            needHash: withdrawnNeed.needHash,
                        })
                    }
                    open={withdrawnNeed !== undefined}
                    title="Withdraw this need?"
                />

                <AlertDialog
                    confirmLabel="Delete app"
                    description="The version of this deployment no longer has the app. Deleting it removes its address, key, sharing, configuration and confirmed needs here."
                    isPending={deleteDormantAppMutation.isPending}
                    onCancel={() => setOpenDialog(undefined)}
                    onConfirm={() => deleteDormantAppMutation.mutate({appInstanceId: appInstance.id})}
                    open={openDialog === 'delete'}
                    title="Delete this app?"
                />
            </SheetContent>
        </Sheet>
    );
};

export default DeployedAppPanel;
