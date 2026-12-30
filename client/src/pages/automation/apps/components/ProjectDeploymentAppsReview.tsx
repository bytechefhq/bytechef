import Button from '@/components/Button/Button';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import AppNeedsConfirmDialog from '@/pages/automation/apps/components/AppNeedsConfirmDialog';
import useAppWorkflowNames from '@/pages/automation/apps/hooks/useAppWorkflowNames';
import useProjectDeploymentApps, {
    ProjectDeploymentAppInstanceType,
    ProjectDeploymentRefI,
} from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import {
    describeMissingAppNeed,
    fromConfirmedAppNeed,
    getMissingNeedLinkTexts,
    getMissingNeedVisitorTexts,
} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {AppAgentNeedType} from '@/pages/automation/apps/utils/appNeeds';
import {
    TABLE_VISITORS_LABEL,
    getNeededTableSignInTexts,
    getOpenedOwnRowsTexts,
    toTableVisitorContext,
} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import getLiveProjectVersions from '@/pages/automation/apps/utils/getLiveProjectVersions';
import hasSameCallableInputSchema from '@/pages/automation/apps/utils/hasSameCallableInputSchema';
import {toEnvironmentName} from '@/shared/constants';
import {Workflow} from '@/shared/middleware/automation/configuration';
import {
    AppHostingTarget,
    AppNeedKind,
    AppVersionsQuery,
    useAppConfirmedNeedsQuery,
    useAppMissingNeedsQuery,
    useAppVersionsQuery,
} from '@/shared/middleware/graphql';
import {useGetProjectVersionWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {Fragment, useCallback, useEffect, useMemo, useState} from 'react';

const toReviewStateKey = (appInstanceId: string, projectVersion: number) => `${appInstanceId}:${projectVersion}`;

const hasProjectVersion = (appVersionsData: AppVersionsQuery | undefined, projectVersion: number) =>
    appVersionsData
        ? appVersionsData.appVersions.some((appVersion) => appVersion.projectVersion === projectVersion)
        : undefined;

interface AppReviewStateI {
    blocked: boolean;
    visible: boolean;
}

interface AppReviewItemProps {
    appInstance: ProjectDeploymentAppInstanceType;
    canManage: boolean;
    disabledWorkflowUuids: string[];
    newProjectVersion: number;
    onStateChange: (reviewStateKey: string, state: AppReviewStateI) => void;
    projectId?: number;
    projectUuid?: string;
    workflows: Workflow[];
}

const AppReviewItem = ({
    appInstance,
    canManage,
    disabledWorkflowUuids,
    newProjectVersion,
    onStateChange,
    projectId,
    projectUuid,
    workflows,
}: AppReviewItemProps) => {
    const [confirmDialogOpen, setConfirmDialogOpen] = useState(false);

    const {data: appVersionsData, isError: appVersionsError} = useAppVersionsQuery({appId: appInstance.app.id});

    const inNewVersion = hasProjectVersion(appVersionsData, newProjectVersion);

    const {data: missingNeedsData, isError: missingNeedsError} = useAppMissingNeedsQuery(
        {appInstanceId: appInstance.id, projectVersion: newProjectVersion},
        {enabled: appInstance.enabled && inNewVersion === true}
    );

    const checksOnlineScreen =
        appInstance.enabled &&
        appInstance.hostingTarget !== AppHostingTarget.Bytechef &&
        inNewVersion === true &&
        !!projectUuid;

    const {data: confirmedNeedsData, isError: confirmedNeedsError} = useAppConfirmedNeedsQuery(
        {appInstanceId: appInstance.id},
        {enabled: checksOnlineScreen}
    );

    const calledWorkflowUuids = useMemo(
        () =>
            checksOnlineScreen
                ? (confirmedNeedsData?.appConfirmedNeeds.needs ?? []).flatMap((confirmedNeed) => {
                      if (confirmedNeed.kind !== AppNeedKind.Workflow || !confirmedNeed.usedByLiveVersion) {
                          return [];
                      }

                      const {projectUuid: neededProjectUuid, workflowUuid} = (confirmedNeed.need ?? {}) as {
                          projectUuid?: string;
                          workflowUuid?: string;
                      };

                      return neededProjectUuid === projectUuid && workflowUuid ? [workflowUuid] : [];
                  })
                : [],
        [checksOnlineScreen, confirmedNeedsData, projectUuid]
    );

    const calledAgents = useMemo(
        () =>
            checksOnlineScreen
                ? (confirmedNeedsData?.appConfirmedNeeds.needs ?? []).flatMap((confirmedNeed) => {
                      if (confirmedNeed.kind !== AppNeedKind.Agent || !confirmedNeed.usedByLiveVersion) {
                          return [];
                      }

                      const agentNeed = fromConfirmedAppNeed(confirmedNeed.kind, confirmedNeed.need)
                          .need as AppAgentNeedType;

                      return agentNeed.projectUuid === projectUuid && agentNeed.workflowUuid ? [agentNeed] : [];
                  })
                : [],
        [checksOnlineScreen, confirmedNeedsData, projectUuid]
    );

    const onlineProjectVersion = appInstance.currentDeployment?.appVersion.projectVersion ?? appInstance.projectVersion;

    const comparesInputSchemas =
        calledWorkflowUuids.length > 0 &&
        projectId !== undefined &&
        onlineProjectVersion !== null &&
        onlineProjectVersion !== newProjectVersion;

    const {data: onlineWorkflows, isError: onlineWorkflowsError} = useGetProjectVersionWorkflowsQuery(
        projectId!,
        onlineProjectVersion!,
        true,
        comparesInputSchemas
    );

    const newAppVersion = appVersionsData?.appVersions.find(
        (appVersion) => appVersion.projectVersion === newProjectVersion
    );

    const switchedOffWorkflowUuids = useMemo(() => {
        if (!appInstance.enabled || !projectUuid) {
            return [];
        }

        const neededWorkflowUuids = (newAppVersion?.neededWorkflows ?? []).flatMap((neededWorkflow) =>
            neededWorkflow.projectUuid === projectUuid ? [neededWorkflow.workflowUuid] : []
        );

        return [...new Set(neededWorkflowUuids)].filter((workflowUuid) => disabledWorkflowUuids.includes(workflowUuid));
    }, [appInstance.enabled, disabledWorkflowUuids, newAppVersion, projectUuid]);

    const switchedOffAgents =
        appInstance.enabled && projectUuid
            ? (newAppVersion?.neededAgents ?? []).filter(
                  (neededAgent) =>
                      neededAgent.projectUuid === projectUuid &&
                      disabledWorkflowUuids.includes(neededAgent.workflowUuid)
              )
            : [];

    const {workflowLabel} = useAppWorkflowNames(
        appInstance.workspaceId,
        calledAgents.length > 0 ||
            calledWorkflowUuids.length > 0 ||
            switchedOffAgents.length > 0 ||
            switchedOffWorkflowUuids.length > 0
    );

    const missingNeeds = useMemo(
        () => (appInstance.enabled && inNewVersion ? (missingNeedsData?.appMissingNeeds ?? []) : []),
        [appInstance.enabled, inNewVersion, missingNeedsData]
    );

    const toWorkflowLabels = (
        workflowUuids: string[],
        agents: Pick<AppAgentNeedType, 'label' | 'workflowUuid'>[] = []
    ) =>
        [
            ...new Set(
                [...workflowUuids.map((workflowUuid) => ({label: undefined, workflowUuid})), ...agents].map(
                    ({label, workflowUuid}) =>
                        toVisibleName(workflowLabel({label, projectUuid: projectUuid!, workflowUuid}))
                )
            ),
        ].join(', ');

    const checking =
        (inNewVersion === undefined && !appVersionsError) ||
        (appInstance.enabled &&
            ((inNewVersion === true && missingNeedsData === undefined && !missingNeedsError) ||
                (checksOnlineScreen && confirmedNeedsData === undefined && !confirmedNeedsError) ||
                (comparesInputSchemas && onlineWorkflows === undefined && !onlineWorkflowsError)));

    const checkFailed =
        (appVersionsError && appVersionsData === undefined) ||
        (missingNeedsError && missingNeedsData === undefined) ||
        (confirmedNeedsError && confirmedNeedsData === undefined) ||
        (onlineWorkflowsError && onlineWorkflows === undefined);

    const droppedWorkflowUuids = calledWorkflowUuids.filter(
        (workflowUuid) => !workflows.some((workflow) => workflow.workflowUuid === workflowUuid)
    );

    const droppedAgents = calledAgents.filter(
        ({workflowUuid}) => !workflows.some((workflow) => workflow.workflowUuid === workflowUuid)
    );

    const dropsCalled = droppedAgents.length > 0 || droppedWorkflowUuids.length > 0;

    const changedWorkflowUuids = calledWorkflowUuids.filter((workflowUuid) => {
        const newWorkflow = workflows.find((workflow) => workflow.workflowUuid === workflowUuid);
        const onlineWorkflow = onlineWorkflows?.find((workflow) => workflow.workflowUuid === workflowUuid);

        return !!newWorkflow && !!onlineWorkflow && !hasSameCallableInputSchema(onlineWorkflow, newWorkflow);
    });

    const leavesDeployment = appInstance.inVersion && inNewVersion === false;

    const environmentName = toEnvironmentName(Number(appInstance.environmentId));

    const visitorContext = toTableVisitorContext(appInstance);

    const liveProjectVersions = getLiveProjectVersions(appInstance);

    const ownedTableKeys = (appVersionsData?.appVersions ?? [])
        .filter(({projectVersion}) => liveProjectVersions.includes(projectVersion))
        .flatMap(({neededTables}) => neededTables.filter(({ownerColumn}) => ownerColumn).map(({key}) => key));

    const describeOpenedOwnRows = (tableKey: string) => {
        const neededTable = newAppVersion?.neededTables.find(({key}) => key === tableKey);

        return neededTable && ownedTableKeys.includes(tableKey)
            ? getOpenedOwnRowsTexts({
                  hostingTarget: appInstance.hostingTarget,
                  isSwitchedOff: !appInstance.enabled,
                  neededTable,
                  projectVersion: newProjectVersion,
                  userAuthMode: appInstance.userAuthMode,
              })
            : [];
    };

    const describedTables = (newAppVersion?.neededTables ?? [])
        .filter(
            ({key}) => !missingNeeds.some(({key: missingKey, kind}) => kind === AppNeedKind.Table && missingKey === key)
        )
        .map((neededTable) => ({
            key: neededTable.key,
            texts: [
                ...describeOpenedOwnRows(neededTable.key),
                ...getNeededTableSignInTexts(neededTable, {...visitorContext, isSwitchedOff: !appInstance.enabled}),
            ],
        }))
        .filter(({texts}) => texts.length > 0);

    const visible =
        leavesDeployment ||
        checkFailed ||
        missingNeeds.length > 0 ||
        dropsCalled ||
        changedWorkflowUuids.length > 0 ||
        switchedOffAgents.length > 0 ||
        switchedOffWorkflowUuids.length > 0 ||
        describedTables.length > 0;

    useEffect(() => {
        onStateChange(toReviewStateKey(appInstance.id, newProjectVersion), {
            blocked: checking || missingNeeds.length > 0,
            visible,
        });
    }, [appInstance.id, checking, missingNeeds.length, newProjectVersion, onStateChange, visible]);

    if (!visible) {
        return null;
    }

    return (
        <li aria-label={appInstance.app.name} className="space-y-2 text-sm">
            {leavesDeployment && (
                <p>
                    {`Version V${newProjectVersion} does not have ${appInstance.app.name}, so it ${appInstance.enabled ? 'goes offline' : 'leaves'} in this deployment. Its URL, key, sign-in, sharing and confirmed needs are kept for a later version that has it.`}
                </p>
            )}

            {checkFailed && (
                <p className="text-content-destructive-primary">{`${appInstance.app.name} could not be checked.`}</p>
            )}

            {dropsCalled && (
                <p className="text-content-warning-primary">
                    {`The screen of ${appInstance.app.name} that is online still calls ${toWorkflowLabels(droppedWorkflowUuids, droppedAgents)}, which version V${newProjectVersion} drops. Those calls fail until a release of the app that no longer calls it is online.`}
                </p>
            )}

            {changedWorkflowUuids.length > 0 && (
                <p className="text-content-warning-primary">
                    {`The screen of ${appInstance.app.name} that is online still calls ${toWorkflowLabels(changedWorkflowUuids)}, whose input schema version V${newProjectVersion} changes. Those calls can fail until a release of the app for version V${newProjectVersion} is online.`}
                </p>
            )}

            {switchedOffWorkflowUuids.length > 0 && (
                <p className="text-content-warning-primary">
                    {`${appInstance.app.name} needs ${toWorkflowLabels(switchedOffWorkflowUuids)}, which is switched off. Its calls fail until the workflow is switched on.`}
                </p>
            )}

            {switchedOffAgents.length > 0 && (
                <p className="text-content-warning-primary">
                    {`${appInstance.app.name} needs ${toWorkflowLabels([], switchedOffAgents)}, which is switched off. Its calls fail until the agent is switched on.`}
                </p>
            )}

            {describedTables.map(({key, texts}) => {
                const tableLabel = describeMissingAppNeed({key, kind: AppNeedKind.Table});

                return (
                    <Fragment key={key}>
                        <p className="text-sm font-medium">{tableLabel}</p>

                        <AppLinkTexts ariaLabel={`${TABLE_VISITORS_LABEL} of ${tableLabel}`} texts={texts} />
                    </Fragment>
                );
            })}

            {missingNeeds.length > 0 && (
                <div className="space-y-2">
                    <p className="text-content-destructive-primary">
                        {`${appInstance.app.name} needs what nobody confirmed in ${environmentName} yet: ${missingNeeds.map(describeMissingAppNeed).join(', ')}`}
                    </p>

                    {missingNeeds.map((missingNeed) => {
                        const visitorTexts = [
                            ...(missingNeed.kind === AppNeedKind.Table ? describeOpenedOwnRows(missingNeed.key) : []),
                            ...getMissingNeedVisitorTexts(missingNeed, visitorContext),
                        ];

                        return (
                            <Fragment key={`${missingNeed.kind}:${missingNeed.key}`}>
                                {visitorTexts.length > 0 && (
                                    <p className="text-sm font-medium">{describeMissingAppNeed(missingNeed)}</p>
                                )}

                                <AppLinkTexts
                                    ariaLabel={`${TABLE_VISITORS_LABEL} of ${describeMissingAppNeed(missingNeed)}`}
                                    texts={visitorTexts}
                                />

                                <AppLinkTexts
                                    ariaLabel={`What the links of ${describeMissingAppNeed(missingNeed)} open`}
                                    texts={getMissingNeedLinkTexts(missingNeed, visitorContext.isStandalone)}
                                />
                            </Fragment>
                        );
                    })}

                    <Button
                        label={canManage ? 'Confirm needs' : 'Who can confirm'}
                        onClick={() => setConfirmDialogOpen(true)}
                        size="sm"
                        variant="outline"
                    />
                </div>
            )}

            {confirmDialogOpen && (
                <AppNeedsConfirmDialog
                    appInstance={appInstance}
                    canManage={canManage}
                    missingNeeds={missingNeeds}
                    onOpenChange={setConfirmDialogOpen}
                    projectId={projectId}
                    projectVersion={newProjectVersion}
                />
            )}
        </li>
    );
};

interface ProjectDeploymentAppsReviewProps {
    disabledWorkflowUuids: string[];
    newProjectVersion: number;
    onBlockedChange: (blocked: boolean) => void;
    projectDeployment: ProjectDeploymentRefI;
    projectUuid?: string;
    workflows: Workflow[];
}

const ProjectDeploymentAppsReview = ({
    disabledWorkflowUuids,
    newProjectVersion,
    onBlockedChange,
    projectDeployment,
    projectUuid,
    workflows,
}: ProjectDeploymentAppsReviewProps) => {
    const [reviewStates, setReviewStates] = useState<Record<string, AppReviewStateI>>({});

    const {appInstances, canManage, error, isLoading} = useProjectDeploymentApps(projectDeployment);

    const handleStateChange = useCallback(
        (reviewStateKey: string, state: AppReviewStateI) =>
            setReviewStates((previousStates) =>
                previousStates[reviewStateKey]?.blocked === state.blocked &&
                previousStates[reviewStateKey]?.visible === state.visible
                    ? previousStates
                    : {...previousStates, [reviewStateKey]: state}
            ),
        []
    );

    const currentStates = appInstances.map(
        (appInstance) => reviewStates[toReviewStateKey(appInstance.id, newProjectVersion)]
    );

    const blocked = isLoading || currentStates.some((state) => !state || state.blocked);
    const visible = currentStates.some((state) => state?.visible);

    useEffect(() => {
        onBlockedChange(blocked);
    }, [blocked, onBlockedChange]);

    if (error && appInstances.length === 0) {
        return (
            <section aria-label="Apps" className="space-y-2">
                <h3 className="text-sm font-semibold">Apps</h3>

                <p className="text-sm text-content-destructive-primary">The apps could not be checked.</p>
            </section>
        );
    }

    if (appInstances.length === 0) {
        return null;
    }

    return (
        <section aria-label="Apps" className={visible ? 'space-y-2' : 'hidden'}>
            <h3 className="text-sm font-semibold">Apps</h3>

            <ul className="space-y-3">
                {appInstances.map((appInstance) => (
                    <AppReviewItem
                        appInstance={appInstance}
                        canManage={canManage}
                        disabledWorkflowUuids={disabledWorkflowUuids}
                        key={appInstance.id}
                        newProjectVersion={newProjectVersion}
                        onStateChange={handleStateChange}
                        projectId={projectDeployment.projectId}
                        projectUuid={projectUuid}
                        workflows={workflows}
                    />
                ))}
            </ul>
        </section>
    );
};

export default ProjectDeploymentAppsReview;
