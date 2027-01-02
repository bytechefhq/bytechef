import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {useGetApiCollectionsQuery} from '@/ee/shared/mutations/automation/apiCollections.queries';
import AppAgentAbilities from '@/pages/automation/apps/components/AppAgentAbilities';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import AppNeedChoiceField from '@/pages/automation/apps/components/AppNeedChoiceField';
import AppSecretKeyView from '@/pages/automation/apps/components/AppSecretKeyView';
import {
    APP_NEED_LIST_ERRORS,
    APP_USER_AUTH_MODE_LABELS,
    DATA_TABLE_EDIT_SCOPE,
    DATA_TABLE_VIEW_SCOPE,
} from '@/pages/automation/apps/constants';
import useAppAgents, {AppAgentRefI, AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import useAppUserAuthAvailability from '@/pages/automation/apps/hooks/useAppUserAuthAvailability';
import {isAppNeedsChangedError} from '@/pages/automation/apps/utils/appErrors';
import {describeMovedLinks, getTableLinkTexts} from '@/pages/automation/apps/utils/appLinkTexts';
import {AppNeedGroupType, AppTableNeedType, EMPTY_APP_NEEDS} from '@/pages/automation/apps/utils/appNeeds';
import {
    TABLE_VISITORS_LABEL,
    describeMissingTableRight,
    getTableVisitorTexts,
} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import invalidateAppDraftQueries from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import {DEVELOPMENT_ENVIRONMENT, toEnvironmentName} from '@/shared/constants';
import {
    AppKind,
    AppNeedKind,
    AppUserAuthMode,
    EnvironmentEnum,
    useAppBindableAgentsQuery,
    useAppDraftQuery,
    useAppPreviewQuery,
    useDataTablesQuery,
    useMyWorkspaceScopesQuery,
    useRotateAppPreviewKeyMutation,
    useSetAppPreviewChoicesMutation,
    useUpdateAppPreviewUserAuthMutation,
} from '@/shared/middleware/graphql';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {useQueryClient} from '@tanstack/react-query';
import {EyeIcon} from 'lucide-react';
import {useMemo, useState} from 'react';

type ChoiceGroupType = Exclude<AppNeedGroupType, 'workflows'> | 'projectDeployments';

type ChoicesType = Record<ChoiceGroupType, Record<string, string>>;

const NEED_KIND_CHOICE_GROUPS: Record<AppNeedKind, ChoiceGroupType> = {
    [AppNeedKind.Agent]: 'agents',
    [AppNeedKind.ApiCollection]: 'apiCollections',
    [AppNeedKind.Connection]: 'connections',
    [AppNeedKind.Table]: 'tables',
    [AppNeedKind.Workflow]: 'projectDeployments',
};

const toEditedChoiceInputs = (editedChoices: Record<string, string> | undefined, needs: {key: string}[]) =>
    needs.flatMap(({key}) => {
        const id = editedChoices?.[key];

        return id ? [{id, key}] : [];
    });

const getListError = (kind: AppNeedKind, failed: boolean) => (failed ? APP_NEED_LIST_ERRORS[kind] : undefined);

interface NeededAgentProps {
    appAgents: AppAgentType[];
    choiceUnsaved?: boolean;
    failed?: boolean;
    need: AppAgentRefI;
}

const NeededAgent = ({appAgents, choiceUnsaved = false, failed = false, need}: NeededAgentProps) => {
    const appAgent = appAgents.find(
        ({projectUuid, workflowUuid}) => projectUuid === need.projectUuid && workflowUuid === need.workflowUuid
    );

    if (!appAgent) {
        return <AppAgentAbilities failed={failed} />;
    }

    const {abilities, projectName, workflowUuid} = appAgent;

    return (
        <div className="space-y-1">
            <bdi className="block text-sm font-medium break-words">
                {toVisibleName([projectName, abilities.label || workflowUuid].filter(Boolean).join(' / '))}
            </bdi>

            {choiceUnsaved ? (
                <p className="text-sm text-content-neutral-secondary">
                    Save the choices to see what the agent can do there.
                </p>
            ) : (
                <AppAgentAbilities abilities={abilities} preview />
            )}
        </div>
    );
};

interface AppPreviewTabProps {
    app: {id: string; kind: AppKind; projectId: string; workspaceId: string};
}

const AppPreviewTab = ({app}: AppPreviewTabProps) => {
    const [editedChoices, setEditedChoices] = useState<Partial<ChoicesType> | undefined>();
    const [editedWorkflowProjectDeploymentId, setEditedWorkflowProjectDeploymentId] = useState<string | undefined>();
    const [needsChanged, setNeedsChanged] = useState(false);
    const [shownNeedsSha256, setShownNeedsSha256] = useState<string | undefined>();
    const [rotateDialogOpen, setRotateDialogOpen] = useState(false);
    const [secretKey, setSecretKey] = useState<string | undefined>();

    const standalone = app.kind === AppKind.Standalone;

    const queryClient = useQueryClient();

    const {data: draftData} = useAppDraftQuery({appId: app.id});

    const {data: previewData, error, isLoading} = useAppPreviewQuery({appId: app.id});

    const {data: scopesData, isLoading: scopesLoading} = useMyWorkspaceScopesQuery(
        {environment: EnvironmentEnum.Development, workspaceId: app.workspaceId},
        {enabled: standalone}
    );

    const developmentScopes = standalone ? scopesData?.myWorkspaceScopes : undefined;

    const rightsLoading = standalone && scopesLoading;

    const {data: dataTablesData, isError: dataTablesError} = useDataTablesQuery(
        {environmentId: String(DEVELOPMENT_ENVIRONMENT), workspaceId: app.workspaceId},
        {enabled: !rightsLoading && (!developmentScopes || developmentScopes.includes(DATA_TABLE_VIEW_SCOPE))}
    );

    const {
        data: projects,
        isError: projectsError,
        isLoading: projectsLoading,
    } = useGetWorkspaceProjectsQuery({id: Number(app.workspaceId)});

    const {data: projectDeployments, isError: projectDeploymentsError} = useGetWorkspaceProjectDeploymentsQuery({
        environmentId: DEVELOPMENT_ENVIRONMENT,
        id: Number(app.workspaceId),
    });

    const {data: connections, isError: connectionsError} = useGetWorkspaceConnectionsQuery(
        {environmentId: DEVELOPMENT_ENVIRONMENT, id: Number(app.workspaceId)},
        app.kind === AppKind.Standalone
    );

    const {data: apiCollections, isError: apiCollectionsError} = useGetApiCollectionsQuery(
        {environmentId: DEVELOPMENT_ENVIRONMENT, id: Number(app.workspaceId)},
        app.kind === AppKind.Standalone
    );

    const {userAuthAvailable} = useAppUserAuthAvailability(app.workspaceId, app.kind === AppKind.Standalone);

    const invalidatePreview = () => {
        void queryClient.invalidateQueries({queryKey: ['appPreview']});
        void queryClient.invalidateQueries({queryKey: ['byteChefAppBuilderState']});
    };

    const setAppPreviewChoicesMutation = useSetAppPreviewChoicesMutation({
        onError: (error) => {
            setNeedsChanged(isAppNeedsChangedError(error));

            void invalidateAppDraftQueries(queryClient);
        },
        onSuccess: () => {
            setEditedChoices(undefined);
            setEditedWorkflowProjectDeploymentId(undefined);
            setNeedsChanged(false);
            setShownNeedsSha256(undefined);

            void invalidateAppDraftQueries(queryClient);
        },
    });

    const rotateAppPreviewKeyMutation = useRotateAppPreviewKeyMutation({
        onSuccess: (data) => {
            setRotateDialogOpen(false);
            setSecretKey(data.rotateAppPreviewKey.secretKey ?? undefined);

            invalidatePreview();
        },
    });

    const updateAppPreviewUserAuthMutation = useUpdateAppPreviewUserAuthMutation({onSuccess: invalidatePreview});

    const acceptedNeeds = draftData?.appDraft.acceptedNeeds ?? EMPTY_APP_NEEDS;

    const acceptedNeedsSha256 = draftData?.appDraft.acceptedNeedsSha256 ?? undefined;

    const needsChangedSinceShown = !!shownNeedsSha256 && shownNeedsSha256 !== acceptedNeedsSha256;

    const preview = previewData?.appPreview;

    const usesAgents = acceptedNeeds.agents.length > 0 || acceptedNeeds.workflows.length > 0;

    const {appAgents, failed: agentsFailed} = useAppAgents({
        appInstanceId: preview?.appInstance.id,
        enabled: usesAgents,
    });

    const savedChoices = useMemo(() => {
        const choices: ChoicesType = {
            agents: {},
            apiCollections: {},
            connections: {},
            projectDeployments: {},
            tables: {},
        };

        for (const need of preview?.choices?.needs ?? []) {
            if (need.fillingId) {
                choices[NEED_KIND_CHOICE_GROUPS[need.kind]][need.key] = need.fillingId;
            }
        }

        return choices;
    }, [preview?.choices?.needs]);

    const choices: ChoicesType = {
        agents: {...savedChoices.agents, ...editedChoices?.agents},
        apiCollections: {...savedChoices.apiCollections, ...editedChoices?.apiCollections},
        connections: {...savedChoices.connections, ...editedChoices?.connections},
        projectDeployments: {...savedChoices.projectDeployments, ...editedChoices?.projectDeployments},
        tables: {...savedChoices.tables, ...editedChoices?.tables},
    };

    const workflowProjectDeploymentId =
        editedWorkflowProjectDeploymentId ?? preview?.workflowProjectDeploymentId ?? undefined;

    const projectIdsByUuid = useMemo(
        () => new Map((projects ?? []).map((project) => [project.uuid, project.id])),
        [projects]
    );

    const getDeploymentItems = (projectId?: number) =>
        (projectDeployments ?? [])
            .filter((projectDeployment) => projectDeployment.projectId === projectId)
            .map((projectDeployment) => ({label: projectDeployment.name ?? '', value: String(projectDeployment.id)}));

    const ownWorkflowNeeds = acceptedNeeds.workflows.filter(
        (workflowNeed) => projectIdsByUuid.get(workflowNeed.projectUuid) === Number(app.projectId)
    );

    const otherWorkflowNeeds = acceptedNeeds.workflows.filter(
        (workflowNeed) => projectIdsByUuid.get(workflowNeed.projectUuid) !== Number(app.projectId)
    );

    const ownAgentNeeds = acceptedNeeds.agents.filter(
        (agentNeed) => projectIdsByUuid.get(agentNeed.projectUuid) === Number(app.projectId)
    );

    const otherAgentNeeds = acceptedNeeds.agents.filter((agentNeed) => !ownAgentNeeds.includes(agentNeed));

    const {data: bindableAgentsData, isError: bindableAgentsError} = useAppBindableAgentsQuery(
        {appInstanceId: preview?.appInstance.id ?? ''},
        {enabled: !!preview && !projectsLoading && otherAgentNeeds.length > 0}
    );

    const getAgentDeploymentItems = (agentNeed: AppAgentRefI) =>
        (bindableAgentsData?.appBindableAgents ?? [])
            .filter(
                ({projectUuid, workflowUuid}) =>
                    projectUuid === agentNeed.projectUuid && workflowUuid === agentNeed.workflowUuid
            )
            .map(({projectDeploymentId, projectDeploymentName}) => ({
                label: projectDeploymentName ?? '',
                value: projectDeploymentId,
            }));

    const isChoiceUnsaved = (group: ChoiceGroupType, key: string) => choices[group][key] !== savedChoices[group][key];

    const usesOwnDeployment = ownWorkflowNeeds.length > 0 || ownAgentNeeds.length > 0;

    const tableItems = useMemo(
        () => (dataTablesData?.dataTables ?? []).map((dataTable) => ({label: dataTable.baseName, value: dataTable.id})),
        [dataTablesData]
    );

    const workflowsError = getListError(
        AppNeedKind.Workflow,
        (!projects && projectsError) || (!projectDeployments && projectDeploymentsError)
    );

    const setChoice = (group: ChoiceGroupType, key: string, id: string) =>
        setEditedChoices({...editedChoices, [group]: {...editedChoices?.[group], [key]: id}});

    const getMovedLinkColumns = (tableKey: string) =>
        choices.tables[tableKey] === savedChoices.tables[tableKey]
            ? (preview?.choices?.needs ?? [])
                  .filter(({key, kind}) => kind === AppNeedKind.Table && key === tableKey)
                  .flatMap(({movedLinkColumns}) => movedLinkColumns)
            : [];

    const getTableError = ({operations}: AppTableNeedType) =>
        (developmentScopes &&
            describeMissingTableRight({
                canEdit: developmentScopes.includes(DATA_TABLE_EDIT_SCOPE),
                canView: developmentScopes.includes(DATA_TABLE_VIEW_SCOPE),
                environmentName: toEnvironmentName(DEVELOPMENT_ENVIRONMENT),
                operations,
            })) ||
        getListError(AppNeedKind.Table, !dataTablesData && dataTablesError);

    const lockedTableKeys = standalone
        ? acceptedNeeds.tables
              .filter((tableNeed) => rightsLoading || !!getTableError(tableNeed))
              .map((tableNeed) => tableNeed.key)
        : [];

    const choicesToSave = {
        agents: toEditedChoiceInputs(editedChoices?.agents, otherAgentNeeds),
        apiCollections: toEditedChoiceInputs(editedChoices?.apiCollections, acceptedNeeds.apiCollections),
        connections: toEditedChoiceInputs(editedChoices?.connections, acceptedNeeds.connections),
        projectDeployments: toEditedChoiceInputs(editedChoices?.projectDeployments, otherWorkflowNeeds),
        tables: acceptedNeeds.tables.flatMap(({key}) => {
            const id =
                editedChoices?.tables?.[key] ||
                (getMovedLinkColumns(key).length > 0 ? savedChoices.tables[key] : undefined);

            return id && !lockedTableKeys.includes(key) ? [{id, key}] : [];
        }),
    };

    const workflowProjectDeploymentIdToSave = usesOwnDeployment ? editedWorkflowProjectDeploymentId : undefined;

    const hasChoicesToSave =
        !!workflowProjectDeploymentIdToSave ||
        Object.values(choicesToSave).some((choiceInputs) => choiceInputs.length > 0);

    const hasEdits = !!editedChoices || !!editedWorkflowProjectDeploymentId;

    if (!shownNeedsSha256 && acceptedNeedsSha256 && hasChoicesToSave) {
        setShownNeedsSha256(acceptedNeedsSha256);
    } else if (shownNeedsSha256 && !hasChoicesToSave && !hasEdits) {
        setShownNeedsSha256(undefined);
    }

    const saveChoices = () =>
        setAppPreviewChoicesMutation.mutate({
            acceptedNeedsSha256,
            appId: app.id,
            choices: choicesToSave,
            ...(workflowProjectDeploymentIdToSave
                ? {workflowProjectDeploymentId: workflowProjectDeploymentIdToSave}
                : {}),
        });

    const getLinkTexts = (tableNeed: AppTableNeedType) => {
        const movedLinkColumns = getMovedLinkColumns(tableNeed.key);

        return [...describeMovedLinks(movedLinkColumns), ...getTableLinkTexts(tableNeed, movedLinkColumns, standalone)];
    };

    return (
        <PageLoader errors={[error as Error | null]} loading={isLoading || projectsLoading}>
            {!preview ? (
                <EmptyState
                    description="Accept the draft of the app to start its preview in the Development environment."
                    icon={<EyeIcon />}
                    title="No preview yet"
                />
            ) : (
                <div className="flex flex-col gap-6">
                    <section aria-label="Choices" className="space-y-3">
                        <h2 className="text-sm font-semibold">What the preview uses</h2>

                        <p className="text-sm text-content-neutral-secondary">
                            Choose what fills each accepted need in the Development environment.
                        </p>

                        {(preview.missingNeeds ?? []).length > 0 && (
                            <div className="space-y-1 text-sm">
                                <p>The preview still misses:</p>

                                <ul className="list-inside list-disc text-content-neutral-secondary">
                                    {preview.missingNeeds.map((missingNeed) => (
                                        <li key={missingNeed}>{missingNeed}</li>
                                    ))}
                                </ul>
                            </div>
                        )}

                        {usesOwnDeployment && (
                            <AppNeedChoiceField
                                error={workflowsError}
                                items={getDeploymentItems(Number(app.projectId))}
                                label="Development deployment of this project"
                                onChange={setEditedWorkflowProjectDeploymentId}
                                value={workflowProjectDeploymentId}
                            />
                        )}

                        {ownWorkflowNeeds.map((workflowNeed) => (
                            <NeededAgent appAgents={appAgents} key={workflowNeed.key} need={workflowNeed} />
                        ))}

                        {otherWorkflowNeeds.map((workflowNeed) => (
                            <div className="space-y-1" key={workflowNeed.key}>
                                <AppNeedChoiceField
                                    error={workflowsError}
                                    items={getDeploymentItems(projectIdsByUuid.get(workflowNeed.projectUuid))}
                                    label={`Deployment for ${workflowNeed.key}`}
                                    onChange={(id) => setChoice('projectDeployments', workflowNeed.key, id)}
                                    value={choices.projectDeployments[workflowNeed.key]}
                                />

                                <NeededAgent
                                    appAgents={appAgents}
                                    choiceUnsaved={isChoiceUnsaved('projectDeployments', workflowNeed.key)}
                                    need={workflowNeed}
                                />
                            </div>
                        ))}

                        {ownAgentNeeds.map((agentNeed) => (
                            <NeededAgent
                                appAgents={appAgents}
                                failed={agentsFailed}
                                key={agentNeed.key}
                                need={agentNeed}
                            />
                        ))}

                        {otherAgentNeeds.map((agentNeed) => (
                            <div className="space-y-1" key={agentNeed.key}>
                                <AppNeedChoiceField
                                    error={getListError(AppNeedKind.Agent, !bindableAgentsData && bindableAgentsError)}
                                    items={getAgentDeploymentItems(agentNeed)}
                                    label={`Deployment for the agent ${agentNeed.key}`}
                                    onChange={(id) => setChoice('agents', agentNeed.key, id)}
                                    value={choices.agents[agentNeed.key]}
                                />

                                {bindableAgentsData && getAgentDeploymentItems(agentNeed).length === 0 && (
                                    <p className="text-sm text-content-neutral-secondary">
                                        No switched-on Development deployment runs this agent for you to choose.
                                    </p>
                                )}

                                <NeededAgent
                                    appAgents={appAgents}
                                    choiceUnsaved={isChoiceUnsaved('agents', agentNeed.key)}
                                    failed={agentsFailed}
                                    need={agentNeed}
                                />
                            </div>
                        ))}

                        {acceptedNeeds.tables.map((tableNeed) => (
                            <div className="space-y-1" key={tableNeed.key}>
                                <AppNeedChoiceField
                                    error={getTableError(tableNeed)}
                                    items={tableItems}
                                    label={`Data table for ${tableNeed.key}`}
                                    onChange={(id) => setChoice('tables', tableNeed.key, id)}
                                    value={choices.tables[tableNeed.key]}
                                />

                                <AppLinkTexts
                                    ariaLabel={TABLE_VISITORS_LABEL}
                                    texts={getTableVisitorTexts({
                                        isSignInOff: preview.appInstance.userAuthMode === AppUserAuthMode.None,
                                        isStandalone: standalone,
                                        tableNeed,
                                    })}
                                />

                                <AppLinkTexts texts={getLinkTexts(tableNeed)} />
                            </div>
                        ))}

                        {acceptedNeeds.connections.map((connectionNeed) => (
                            <AppNeedChoiceField
                                error={getListError(AppNeedKind.Connection, !connections && connectionsError)}
                                items={(connections ?? [])
                                    .filter((connection) => connection.componentName === connectionNeed.componentName)
                                    .map((connection) => ({label: connection.name, value: String(connection.id)}))}
                                key={connectionNeed.key}
                                label={`Connection for ${connectionNeed.key}`}
                                onChange={(id) => setChoice('connections', connectionNeed.key, id)}
                                value={choices.connections[connectionNeed.key]}
                            />
                        ))}

                        {acceptedNeeds.apiCollections.map((apiCollectionNeed) => (
                            <AppNeedChoiceField
                                error={getListError(AppNeedKind.ApiCollection, !apiCollections && apiCollectionsError)}
                                items={(apiCollections ?? []).map((apiCollection) => ({
                                    label: apiCollection.name,
                                    value: String(apiCollection.id),
                                }))}
                                key={apiCollectionNeed.key}
                                label={`API collection for ${apiCollectionNeed.key}`}
                                onChange={(id) => setChoice('apiCollections', apiCollectionNeed.key, id)}
                                value={choices.apiCollections[apiCollectionNeed.key]}
                            />
                        ))}

                        {(needsChanged || needsChangedSinceShown) && (
                            <p
                                className="rounded-md border border-stroke-destructive-secondary p-3 text-sm"
                                key={acceptedNeedsSha256}
                                role="alert"
                            >
                                {`The needs of this app changed since you opened them${needsChanged ? ', so your choices were not saved' : ''}. The new needs are shown above. Check them and save again.`}
                            </p>
                        )}

                        <Button
                            disabled={!hasChoicesToSave || setAppPreviewChoicesMutation.isPending}
                            label="Save choices"
                            onClick={saveChoices}
                        />
                    </section>

                    {standalone && (
                        <section aria-label="Development key" className="space-y-3">
                            <h2 className="text-sm font-semibold">Development key and sign-in</h2>

                            <p className="text-sm text-content-neutral-secondary">
                                {preview.appInstance.secretKeyHint
                                    ? `The host of the app calls ByteChef with the key ending in ${preview.appInstance.secretKeyHint}.`
                                    : 'The host of the app needs a key to call ByteChef.'}
                            </p>

                            <Button
                                disabled={rotateAppPreviewKeyMutation.isPending}
                                label={
                                    preview.appInstance.secretKeyHint
                                        ? 'Rotate Development key'
                                        : 'Create Development key'
                                }
                                onClick={() =>
                                    preview.appInstance.secretKeyHint
                                        ? setRotateDialogOpen(true)
                                        : rotateAppPreviewKeyMutation.mutate({appId: app.id})
                                }
                                variant="outline"
                            />

                            <AlertDialog
                                confirmButtonVariant="default"
                                confirmLabel="Rotate key"
                                description="The current Development key stops working immediately. Update the environment of the app with the new key right after rotating."
                                isPending={rotateAppPreviewKeyMutation.isPending}
                                onCancel={() => setRotateDialogOpen(false)}
                                onConfirm={() => rotateAppPreviewKeyMutation.mutate({appId: app.id})}
                                open={rotateDialogOpen}
                                title="Rotate Development key?"
                            />

                            {secretKey && <AppSecretKeyView secretKey={secretKey} />}

                            <fieldset className="max-w-xs space-y-1 border-0 p-0">
                                <Label>Sign-in</Label>

                                <Select
                                    disabled={updateAppPreviewUserAuthMutation.isPending}
                                    onValueChange={(userAuthMode) =>
                                        updateAppPreviewUserAuthMutation.mutate({
                                            appId: app.id,
                                            userAuthMode: userAuthMode as AppUserAuthMode,
                                        })
                                    }
                                    value={preview.appInstance.userAuthMode}
                                >
                                    <SelectTrigger aria-label="Sign-in">
                                        <SelectValue />
                                    </SelectTrigger>

                                    <SelectContent>
                                        {Object.values(AppUserAuthMode).map((userAuthMode) => (
                                            <SelectItem
                                                disabled={
                                                    userAuthAvailable === false && userAuthMode !== AppUserAuthMode.None
                                                }
                                                key={userAuthMode}
                                                value={userAuthMode}
                                            >
                                                {APP_USER_AUTH_MODE_LABELS[userAuthMode]}
                                            </SelectItem>
                                        ))}
                                    </SelectContent>
                                </Select>
                            </fieldset>
                        </section>
                    )}
                </div>
            )}
        </PageLoader>
    );
};

export default AppPreviewTab;
