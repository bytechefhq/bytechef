import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import AppAgentAbilities from '@/pages/automation/apps/components/AppAgentAbilities';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import AppNeedChoiceField, {AppNeedChoiceItemI} from '@/pages/automation/apps/components/AppNeedChoiceField';
import {APP_NEED_LIST_ERRORS} from '@/pages/automation/apps/constants';
import useAppAgents from '@/pages/automation/apps/hooks/useAppAgents';
import useAppNeedListScopes from '@/pages/automation/apps/hooks/useAppNeedListScopes';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {
    MissingAppNeedType,
    describeMissingAppNeed,
    getMissingNeedLinkTexts,
    getMissingNeedVisitorTexts,
    toRecord,
} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {AppLinkTextI} from '@/pages/automation/apps/utils/appLinkTexts';
import {
    TABLE_VISITORS_LABEL,
    describeMissingTableRight,
    toTableVisitorContext,
} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import {DEVELOPMENT_ENVIRONMENT, toEnvironmentName} from '@/shared/constants';
import {
    AppHostingTarget,
    AppNeedKind,
    AppUserAuthMode,
    DataTablesQuery,
    useConfirmAppNeedsMutation,
    useDataTablesQuery,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {useMemo, useState} from 'react';

type ChoiceGroupType = 'agents' | 'apiCollections' | 'connections' | 'projectDeployments' | 'tables';

type NeedChoiceStatusType = 'cannotList' | 'failed' | 'loading' | 'pick' | 'runsHere';

const KIND_CHOICE_GROUPS: Record<AppNeedKind, ChoiceGroupType> = {
    [AppNeedKind.Agent]: 'agents',
    [AppNeedKind.ApiCollection]: 'apiCollections',
    [AppNeedKind.Connection]: 'connections',
    [AppNeedKind.Table]: 'tables',
    [AppNeedKind.Workflow]: 'projectDeployments',
};

const KIND_CHOICE_LABELS: Record<AppNeedKind, string> = {
    [AppNeedKind.Agent]: 'Agent deployment',
    [AppNeedKind.ApiCollection]: 'API collection',
    [AppNeedKind.Connection]: 'Connection',
    [AppNeedKind.Table]: 'Data table',
    [AppNeedKind.Workflow]: 'Deployment',
};

const CANNOT_LIST_NOTES: Record<AppNeedKind, string> = {
    [AppNeedKind.Agent]: 'You cannot list projects and their deployments here.',
    [AppNeedKind.ApiCollection]: 'You cannot list API collections here.',
    [AppNeedKind.Connection]: 'You cannot list connections here.',
    [AppNeedKind.Table]: 'You cannot list tables here.',
    [AppNeedKind.Workflow]: 'You cannot list projects and their deployments here.',
};

interface NeedChoiceI {
    description: string;
    items: AppNeedChoiceItemI[];
    key: string;
    kind: AppNeedKind;
    label: string;
    linkTexts: AppLinkTextI[];
    missingNeed: MissingAppNeedType;
    note?: string;
    status: NeedChoiceStatusType;
    suggestion?: string;
    visitorTexts: AppLinkTextI[];
}

const sameName = (first: string | undefined, second: string | undefined) =>
    !!first && !!second && first.toLowerCase() === second.toLowerCase();

const hasNeededColumns = (dataTable: DataTablesQuery['dataTables'][number], neededColumns: unknown) =>
    Object.entries(toRecord(neededColumns)).every(([name, type]) =>
        dataTable.columns.some((column) => sameName(column.name, name) && column.type === type)
    );

const describeNoFittingTable = (environmentId: number) => {
    const environmentName = toEnvironmentName(environmentId);

    const advice =
        environmentId === DEVELOPMENT_ENVIRONMENT
            ? 'Create it there first.'
            : `Promote the table to ${environmentName} first, or create it there.`;

    return `No data table in ${environmentName} has the columns this app needs. ${advice}`;
};

const suggestByName = (items: AppNeedChoiceItemI[], name: unknown) =>
    typeof name === 'string' ? items.find((item) => sameName(item.label, name))?.label : undefined;

const toMissingList = (needChoice: Omit<NeedChoiceI, 'status'>, failed: boolean): NeedChoiceI =>
    failed
        ? {...needChoice, note: APP_NEED_LIST_ERRORS[needChoice.kind], status: 'failed'}
        : {...needChoice, status: 'loading'};

const hasKind = (missingNeeds: MissingAppNeedType[], kind: AppNeedKind) =>
    missingNeeds.some((missingNeed) => missingNeed.kind === kind);

const RUN_NEED_KINDS = [AppNeedKind.Agent, AppNeedKind.Workflow];

const hasRunNeed = (missingNeeds: MissingAppNeedType[]) =>
    missingNeeds.some((missingNeed) => RUN_NEED_KINDS.includes(missingNeed.kind));

interface MissingAgentProps {
    appAgents: ReturnType<typeof useAppAgents>;
    missingNeed: MissingAppNeedType;
}

const MissingAgent = ({appAgents, missingNeed}: MissingAgentProps) => {
    const {failed, getAbilities, loaded} = appAgents;

    if (!RUN_NEED_KINDS.includes(missingNeed.kind)) {
        return null;
    }

    const {label, projectUuid, workflowUuid} = toRecord(missingNeed.need);

    const abilities = getAbilities({projectUuid: String(projectUuid), workflowUuid: String(workflowUuid)});

    if (!abilities && (missingNeed.kind === AppNeedKind.Workflow || (!loaded && !failed))) {
        return null;
    }

    const agentLabel = abilities?.label || (typeof label === 'string' ? label : '');

    return (
        <>
            {agentLabel && <bdi className="block text-sm break-words">{toVisibleName(agentLabel)}</bdi>}

            {abilities ? (
                <AppAgentAbilities abilities={abilities} />
            ) : (
                <p className="text-sm text-content-neutral-secondary">
                    {failed ? 'What this agent can do could not be loaded.' : 'You cannot see what this agent can do.'}
                </p>
            )}
        </>
    );
};

export interface AppNeedsConfirmDialogInstanceI {
    app: {id: string; name: string};
    environmentId: string;
    hostingTarget: AppHostingTarget;
    id: string;
    userAuthMode: AppUserAuthMode;
    workspaceId: string;
}

interface AppNeedsConfirmDialogProps {
    appInstance: AppNeedsConfirmDialogInstanceI;
    canManage: boolean;
    missingNeeds: MissingAppNeedType[];
    onOpenChange: (open: boolean) => void;
    projectId?: number;
    projectVersion: number;
}

const AppNeedsConfirmDialog = ({
    appInstance,
    canManage,
    missingNeeds,
    onOpenChange,
    projectId,
    projectVersion,
}: AppNeedsConfirmDialogProps) => {
    const [choices, setChoices] = useState<Record<ChoiceGroupType, Record<string, string>>>({
        agents: {},
        apiCollections: {},
        connections: {},
        projectDeployments: {},
        tables: {},
    });

    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const listScopes = useAppNeedListScopes(appInstance);

    const appAgents = useAppAgents({
        appId: appInstance.app.id,
        appInstanceId: appInstance.id,
        enabled: hasRunNeed(missingNeeds),
    });

    const {data: dataTablesData, isError: dataTablesError} = useDataTablesQuery(
        {environmentId: appInstance.environmentId, workspaceId: appInstance.workspaceId},
        {enabled: canManage && listScopes.tables && hasKind(missingNeeds, AppNeedKind.Table)}
    );

    const {data: projects, isError: projectsError} = useGetWorkspaceProjectsQuery(
        {id: Number(appInstance.workspaceId)},
        canManage && listScopes.projects && hasRunNeed(missingNeeds)
    );

    const {data: projectDeployments, isError: projectDeploymentsError} = useGetWorkspaceProjectDeploymentsQuery(
        {environmentId: Number(appInstance.environmentId), id: Number(appInstance.workspaceId)},
        canManage && listScopes.projectDeployments && hasRunNeed(missingNeeds)
    );

    const {data: connections, isError: connectionsError} = useGetWorkspaceConnectionsQuery(
        {environmentId: Number(appInstance.environmentId), id: Number(appInstance.workspaceId)},
        canManage && listScopes.connections && hasKind(missingNeeds, AppNeedKind.Connection)
    );

    const {data: apiCollections, isError: apiCollectionsError} = useGetApiCollectionsQuery(
        {environmentId: Number(appInstance.environmentId), id: Number(appInstance.workspaceId)},
        canManage && listScopes.apiCollections && hasKind(missingNeeds, AppNeedKind.ApiCollection)
    );

    const confirmAppNeedsMutation = useConfirmAppNeedsMutation({
        onSuccess: () => {
            invalidateAppDeploymentQueries();

            onOpenChange(false);
        },
    });

    const environmentName = toEnvironmentName(Number(appInstance.environmentId));

    const {hostingTarget, userAuthMode} = appInstance;

    const visitorContext = useMemo(
        () => toTableVisitorContext({hostingTarget, userAuthMode}),
        [hostingTarget, userAuthMode]
    );

    const needChoices = useMemo(
        (): NeedChoiceI[] =>
            missingNeeds.map((missingNeed): NeedChoiceI => {
                const {key, kind} = missingNeed;

                const need = toRecord(missingNeed.need);

                const base = {
                    description: describeMissingAppNeed(missingNeed),
                    items: [],
                    key,
                    kind,
                    label: `${KIND_CHOICE_LABELS[kind]} for "${key}"`,
                    linkTexts: getMissingNeedLinkTexts(missingNeed, visitorContext.isStandalone),
                    missingNeed,
                    visitorTexts: getMissingNeedVisitorTexts(missingNeed, visitorContext),
                };

                if (RUN_NEED_KINDS.includes(kind)) {
                    if (!listScopes.projects || !listScopes.projectDeployments) {
                        return {...base, note: CANNOT_LIST_NOTES[kind], status: 'cannotList'};
                    }

                    if (!projects || !projectDeployments) {
                        return toMissingList(base, projectsError || projectDeploymentsError);
                    }

                    const neededKind = kind === AppNeedKind.Agent ? 'agent' : 'workflow';

                    const neededProject = projects.find((project) => project.uuid === need.projectUuid);

                    if (neededProject && neededProject.id === projectId) {
                        return {...base, note: 'Runs in this deployment.', status: 'runsHere'};
                    }

                    const items = projectDeployments
                        .filter(
                            (projectDeployment) => !!neededProject && projectDeployment.projectId === neededProject.id
                        )
                        .map((projectDeployment) => ({
                            label: projectDeployment.name ?? '',
                            value: String(projectDeployment.id),
                        }));

                    return {
                        ...base,
                        items,
                        note: neededProject
                            ? `The ${neededKind} is in the project ${neededProject.name}: choose its deployment in ${environmentName}.`
                            : `The ${neededKind} is in a project you cannot see in this workspace.`,
                        status: 'pick',
                        suggestion: items.length === 1 ? items[0].label : undefined,
                    };
                }

                if (kind === AppNeedKind.Table) {
                    if (visitorContext.isStandalone && (listScopes.loading || listScopes.failed)) {
                        return toMissingList(base, listScopes.failed);
                    }

                    const missingRight = visitorContext.isStandalone
                        ? describeMissingTableRight({
                              canEdit: listScopes.editTables,
                              canView: listScopes.tables,
                              environmentName,
                              operations: Array.isArray(need.operations) ? need.operations : [],
                          })
                        : undefined;

                    if (missingRight) {
                        return {...base, note: missingRight, status: 'cannotList'};
                    }

                    if (!listScopes.tables) {
                        return {...base, note: CANNOT_LIST_NOTES[kind], status: 'cannotList'};
                    }

                    if (!dataTablesData) {
                        return toMissingList(base, dataTablesError);
                    }

                    const items = dataTablesData.dataTables.map((dataTable) => ({
                        label: dataTable.baseName,
                        value: dataTable.id,
                    }));

                    const hasFittingTable = dataTablesData.dataTables.some((dataTable) =>
                        hasNeededColumns(dataTable, need.columns)
                    );

                    if (!hasFittingTable) {
                        return {
                            ...base,
                            items,
                            note: describeNoFittingTable(Number(appInstance.environmentId)),
                            status: 'pick',
                        };
                    }

                    return {...base, items, status: 'pick', suggestion: suggestByName(items, need.tableName)};
                }

                if (kind === AppNeedKind.Connection) {
                    if (!listScopes.connections) {
                        return {...base, note: CANNOT_LIST_NOTES[kind], status: 'cannotList'};
                    }

                    if (!connections) {
                        return toMissingList(base, connectionsError);
                    }

                    const items = connections
                        .filter((connection) => connection.componentName === need.componentName)
                        .map((connection) => ({label: connection.name, value: String(connection.id)}));

                    return {
                        ...base,
                        items,
                        note:
                            typeof need.componentName === 'string'
                                ? `Connections of ${need.componentName} only.`
                                : undefined,
                        status: 'pick',
                    };
                }

                if (!listScopes.apiCollections) {
                    return {...base, note: CANNOT_LIST_NOTES[kind], status: 'cannotList'};
                }

                if (!apiCollections) {
                    return toMissingList(base, apiCollectionsError);
                }

                const items = apiCollections.map((apiCollection) => ({
                    label: apiCollection.name,
                    value: String(apiCollection.id),
                }));

                return {...base, items, status: 'pick', suggestion: suggestByName(items, need.name)};
            }),
        [
            apiCollections,
            apiCollectionsError,
            appInstance.environmentId,
            connections,
            connectionsError,
            dataTablesData,
            dataTablesError,
            environmentName,
            listScopes,
            missingNeeds,
            projectDeployments,
            projectDeploymentsError,
            projectId,
            projects,
            projectsError,
            visitorContext,
        ]
    );

    const linkMoved = missingNeeds.some(({linkColumn}) => !!linkColumn);

    const allRequiredChosen = needChoices.every(
        (needChoice) =>
            needChoice.status === 'runsHere' || !!choices[KIND_CHOICE_GROUPS[needChoice.kind]][needChoice.key]
    );

    const setChoice = (kind: AppNeedKind, key: string, id: string) =>
        setChoices((previousChoices) => ({
            ...previousChoices,
            [KIND_CHOICE_GROUPS[kind]]: {...previousChoices[KIND_CHOICE_GROUPS[kind]], [key]: id},
        }));

    const toChoiceInputs = (group: ChoiceGroupType) =>
        Object.entries(choices[group])
            .filter(([, id]) => !!id)
            .map(([key, id]) => ({id, key}));

    const handleConfirm = () =>
        confirmAppNeedsMutation.mutate({
            appInstanceId: appInstance.id,
            choices: {
                agents: toChoiceInputs('agents'),
                apiCollections: toChoiceInputs('apiCollections'),
                connections: toChoiceInputs('connections'),
                projectDeployments: toChoiceInputs('projectDeployments'),
                tables: toChoiceInputs('tables'),
            },
            projectVersion,
        });

    return (
        <Dialog onOpenChange={onOpenChange} open>
            <DialogContent>
                <DialogMain>
                    <DialogHeader
                        description={
                            linkMoved
                                ? `Version V${projectVersion} of ${appInstance.app.name} needs these in ${environmentName}. A link column no longer links to the table it was confirmed for, so someone has to confirm them again.`
                                : `Version V${projectVersion} of ${appInstance.app.name} needs these in ${environmentName}, and nobody confirmed them there yet.`
                        }
                        title={`What ${appInstance.app.name} needs`}
                    />

                    <DialogBody>
                        <p className="text-sm text-content-neutral-secondary">
                            {canManage
                                ? 'Confirming gives the app what you choose at once. The version that is online now may use it too, wherever its own needs fit within it.'
                                : `Only someone who may manage apps in ${environmentName} can confirm them: a workspace admin there, or a member whose role includes APP_MANAGE there.`}
                        </p>

                        <ul className="space-y-4">
                            {canManage
                                ? needChoices.map((needChoice) => (
                                      <li
                                          aria-label={needChoice.description}
                                          className="space-y-1"
                                          key={`${needChoice.kind}:${needChoice.key}`}
                                      >
                                          <p className="text-sm font-medium">{needChoice.description}</p>

                                          <AppLinkTexts
                                              ariaLabel={TABLE_VISITORS_LABEL}
                                              texts={needChoice.visitorTexts}
                                          />

                                          <AppLinkTexts texts={needChoice.linkTexts} />

                                          <MissingAgent appAgents={appAgents} missingNeed={needChoice.missingNeed} />

                                          {needChoice.status === 'pick' && (
                                              <>
                                                  {(needChoice.kind !== AppNeedKind.Table ||
                                                      needChoice.items.length > 0) && (
                                                      <AppNeedChoiceField
                                                          items={needChoice.items}
                                                          label={needChoice.label}
                                                          onChange={(id) =>
                                                              setChoice(needChoice.kind, needChoice.key, id)
                                                          }
                                                          value={
                                                              choices[KIND_CHOICE_GROUPS[needChoice.kind]][
                                                                  needChoice.key
                                                              ]
                                                          }
                                                      />
                                                  )}

                                                  {needChoice.suggestion && (
                                                      <p className="text-xs text-content-neutral-secondary">
                                                          {`Suggested: ${needChoice.suggestion}`}
                                                      </p>
                                                  )}

                                                  {needChoice.note && (
                                                      <p className="text-xs text-content-neutral-secondary">
                                                          {needChoice.note}
                                                      </p>
                                                  )}
                                              </>
                                          )}

                                          {needChoice.status === 'loading' && (
                                              <p className="text-sm text-content-neutral-secondary">Loading…</p>
                                          )}

                                          {needChoice.status === 'failed' && (
                                              <p className="text-sm text-content-destructive-primary" role="alert">
                                                  {needChoice.note}
                                              </p>
                                          )}

                                          {(needChoice.status === 'runsHere' || needChoice.status === 'cannotList') && (
                                              <p className="text-sm text-content-neutral-secondary">
                                                  {needChoice.note}
                                              </p>
                                          )}
                                      </li>
                                  ))
                                : missingNeeds.map((missingNeed) => (
                                      <li
                                          aria-label={describeMissingAppNeed(missingNeed)}
                                          className="space-y-1 text-sm"
                                          key={`${missingNeed.kind}:${missingNeed.key}`}
                                      >
                                          <p>{describeMissingAppNeed(missingNeed)}</p>

                                          <AppLinkTexts
                                              ariaLabel={TABLE_VISITORS_LABEL}
                                              texts={getMissingNeedVisitorTexts(missingNeed, visitorContext)}
                                          />

                                          <AppLinkTexts
                                              texts={getMissingNeedLinkTexts(missingNeed, visitorContext.isStandalone)}
                                          />

                                          <MissingAgent appAgents={appAgents} missingNeed={missingNeed} />
                                      </li>
                                  ))}
                        </ul>
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton label={canManage ? 'Cancel' : 'Close'} />

                        {canManage && (
                            <Button
                                disabled={!allRequiredChosen || confirmAppNeedsMutation.isPending}
                                label="Confirm"
                                onClick={handleConfirm}
                            />
                        )}
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AppNeedsConfirmDialog;
