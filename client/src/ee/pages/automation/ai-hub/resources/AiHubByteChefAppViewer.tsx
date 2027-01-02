import {TooltipIconButton} from '@/app-runtime/viewer/TooltipIconButton';
import Button from '@/components/Button/Button';
import AiHubOpenInFullViewLink from '@/ee/pages/automation/ai-hub/AiHubOpenInFullViewLink';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubAppViewerButtons from '@/ee/pages/automation/ai-hub/resources/AiHubAppViewerButtons';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import useAppSelection from '@/ee/pages/automation/ai-hub/resources/useAppSelection';
import useAppViewerButtons, {type AppViewerButtonsI} from '@/ee/pages/automation/ai-hub/resources/useAppViewerButtons';
import {useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import AppDraftPanel from '@/pages/automation/apps/components/AppDraftPanel';
import AppNeedsEditor from '@/pages/automation/apps/components/AppNeedsEditor';
import {APP_MANAGE_SCOPE} from '@/pages/automation/apps/constants';
import getAppPath from '@/pages/automation/apps/utils/getAppPath';
import invalidateAppDraftQueries from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {
    AppKind,
    type ByteChefAppBuilderStateQuery,
    EnvironmentEnum,
    useByteChefAppBuilderStateQuery,
    useByteChefAppSourceDiffQuery,
    useByteChefAppsQuery,
    useMyWorkspaceScopesQuery,
    useUndoByteChefAppSourceMutation,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {Undo2Icon} from 'lucide-react';
import {type RefObject, useRef, useState} from 'react';

type BuilderStateType = ByteChefAppBuilderStateQuery['byteChefAppBuilderState'];

const BUILD_TOOL_NAME = 'buildByteChefAppUi';

const ASSET_FILE_EDIT_SCOPE = 'ASSET_FILE_EDIT';

interface PlannedAgentI {
    key: string;
    projectDeploymentId: number | null;
    workflowUuid: string;
}

interface PlannedTableI {
    dataTableId: number | null;
    key: string;
    operations: string[];
    ownerColumn: string | null;
    serverSetValues: Record<string, unknown>;
    writableColumns: string[];
}

interface PlannedWorkflowI {
    key: string;
    projectDeploymentId: number | null;
    workflowUuid: string | null;
}

const toSorted = (values: readonly string[]) => [...values].sort();

const getWorkflowSchemas = (workflows: BuilderStateType['workflows'], knownSchemas: Record<string, string>) =>
    Object.fromEntries(
        workflows.map(({inputSchema, key, name, outputSchema}) => [
            key,
            name === null && knownSchemas[key] ? knownSchemas[key] : JSON.stringify([inputSchema, outputSchema]),
        ])
    );

const getFrameKey = (
    {acceptedSourceSha256, plan, previewInstanceId, tables}: BuilderStateType,
    workflowSchemas: Record<string, string>
) =>
    JSON.stringify([
        previewInstanceId,
        acceptedSourceSha256,
        toSorted(
            (plan.tables as PlannedTableI[]).map(
                ({dataTableId, key, operations, ownerColumn, serverSetValues, writableColumns}) =>
                    JSON.stringify([
                        key,
                        dataTableId,
                        ownerColumn,
                        toSorted(operations),
                        toSorted(writableColumns),
                        toSorted(Object.entries(serverSetValues).map((entry) => JSON.stringify(entry))),
                    ])
            )
        ),
        toSorted(
            tables.map(({columns, key}) =>
                JSON.stringify([key, toSorted(columns.map(({name, type}) => JSON.stringify([name, type])))])
            )
        ),
        toSorted(
            (plan.workflows as PlannedWorkflowI[]).map(({key, projectDeploymentId, workflowUuid}) =>
                JSON.stringify([key, workflowUuid, projectDeploymentId])
            )
        ),
        toSorted(
            ((plan.agents ?? []) as PlannedAgentI[]).map(({key, projectDeploymentId, workflowUuid}) =>
                JSON.stringify([key, workflowUuid, projectDeploymentId])
            )
        ),
        toSorted(Object.entries(workflowSchemas).map((entry) => JSON.stringify(entry))),
    ]);

interface AppPreviewFrameProps {
    builderState: BuilderStateType;
    frameRef: RefObject<HTMLIFrameElement | null>;
    onButtonsChange: (buttons: AppViewerButtonsI | undefined) => void;
}

const AppPreviewFrame = ({builderState, frameRef, onButtonsChange}: AppPreviewFrameProps) => {
    const [knownSchemas, setKnownSchemas] = useState<Record<string, string>>({});

    const {appId, name, previewInstanceId, workflows} = builderState;

    const workflowSchemas = getWorkflowSchemas(workflows, knownSchemas);

    const frameKey = getFrameKey(builderState, workflowSchemas);

    useAppSelection({appId, frameRef, instanceId: previewInstanceId});

    useAppViewerButtons({frameKey, frameRef, instanceId: previewInstanceId, onButtonsChange});

    if (JSON.stringify(workflowSchemas) !== JSON.stringify(knownSchemas)) {
        setKnownSchemas(workflowSchemas);
    }

    return (
        <iframe
            className="size-full border-0"
            key={frameKey}
            ref={frameRef}
            src={`/app-viewer.html?instance=${previewInstanceId}&mode=preview`}
            title={`Preview of ${name}`}
        />
    );
};

const AiHubByteChefAppViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const [buttons, setButtons] = useState<AppViewerButtonsI | undefined>(undefined);

    const frameRef = useRef<HTMLIFrameElement>(null);

    const chatId = useAiHubStore((state) => state.chatId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const development = useEnvironmentStore((state) => state.currentEnvironmentId === DEVELOPMENT_ENVIRONMENT);
    const buildRunning = useAiChatToolCallStore(
        (state) => state.findRunningToolCallByName(BUILD_TOOL_NAME, chatId) !== undefined
    );

    const queryClient = useQueryClient();

    const {
        data: scopesData,
        error: scopesError,
        isLoading: scopesLoading,
    } = useMyWorkspaceScopesQuery(
        {environment: EnvironmentEnum.Development, workspaceId: String(workspaceId)},
        {enabled: development && workspaceId != null}
    );

    const canEditFiles = !!scopesData?.myWorkspaceScopes?.includes(ASSET_FILE_EDIT_SCOPE);

    const canManage = development && !!scopesData?.myWorkspaceScopes?.includes(APP_MANAGE_SCOPE);

    const {data, error, failureReason, isFetching, isLoading, refetch} = useByteChefAppBuilderStateQuery(
        {appId: resourceId},
        {enabled: canManage}
    );

    const builderState = data?.byteChefAppBuilderState;

    const loadError = failureReason ?? error;

    const {
        data: appsData,
        isFetching: appsFetching,
        isLoading: appsLoading,
    } = useByteChefAppsQuery({workspaceId: String(workspaceId)}, {enabled: canManage && loadError != null});

    const {
        data: sourceDiffData,
        error: sourceDiffError,
        isLoading: sourceDiffLoading,
    } = useByteChefAppSourceDiffQuery(
        {appId: resourceId},
        {enabled: canManage && builderState?.draftAccepted === false && !builderState.acceptedSourceSha256}
    );

    const undoByteChefAppSourceMutation = useUndoByteChefAppSourceMutation({
        onError: () => invalidateAppDraftQueries(queryClient),
        onSuccess: () => invalidateAppDraftQueries(queryClient),
    });

    const loadState = getAiHubResourceLoadState({
        error: loadError,
        isListFetching: appsFetching,
        isListLoading: appsLoading,
        isListed: appsData?.byteChefApps.some(({appId}) => appId === resourceId),
        isLoading,
        isResourceLoaded: builderState != null,
    });

    if (!development) {
        return <AiHubViewerMessage message="Switch to Development to preview this app." />;
    }

    if (scopesError && !scopesData) {
        return <AiHubViewerMessage message="Failed to load the app." />;
    }

    if (scopesLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading app..." />;
    }

    if (!canManage) {
        return <AiHubViewerMessage message="Only app managers can preview an app." />;
    }

    if (loadState === 'loading') {
        return <AiHubViewerLoading label="Loading app..." />;
    }

    if (loadState === 'failed') {
        return <AiHubViewerMessage message="Failed to load the app." />;
    }

    if (loadState === 'missing' || !builderState) {
        return <AiHubViewerMessage message="This app no longer exists. It may have been deleted." />;
    }

    const {
        acceptedSourceSha256,
        appId,
        draftAccepted,
        missingNeeds,
        name,
        needsAccepted,
        previewInstanceId,
        projectId,
        sourceUndoable,
        sourceUnread,
    } = builderState;

    const app = {id: appId, kind: AppKind.Bytechef, projectId, workspaceId: String(workspaceId)};

    const accepted = draftAccepted && needsAccepted;
    const sourceExists = !!acceptedSourceSha256 || sourceDiffData?.byteChefAppSourceDiff != null;

    const firstSourceKnown = !sourceDiffLoading && !sourceDiffError;

    const handleUndo = () => {
        if (acceptedSourceSha256) {
            undoByteChefAppSourceMutation.mutate({appId, expectedSha256: acceptedSourceSha256});
        }
    };

    return (
        <div className="flex size-full flex-col">
            <header className="flex shrink-0 items-center justify-between gap-2 border-b border-stroke-neutral-secondary px-3 py-2.5">
                <div className="min-w-0 flex-1">
                    <h2 className="truncate text-sm font-semibold">{name}</h2>

                    <p className="flex flex-wrap gap-x-2 text-xs text-content-neutral-secondary">
                        <span>Preview · Development</span>

                        <span>Uses real Development data</span>
                    </p>
                </div>

                <div className="flex shrink-0 items-center gap-1">
                    {buttons && (
                        <AiHubAppViewerButtons buttons={buttons} frameRef={frameRef} instanceId={previewInstanceId} />
                    )}

                    <TooltipIconButton
                        disabled={
                            buildRunning ||
                            !canEditFiles ||
                            !acceptedSourceSha256 ||
                            !sourceUndoable ||
                            undoByteChefAppSourceMutation.isPending
                        }
                        icon={<Undo2Icon />}
                        label="Undo"
                        onClick={handleUndo}
                        tooltip="Undo the last change"
                    />

                    <AiHubOpenInFullViewLink to={getAppPath({id: appId, projectId})} />
                </div>
            </header>

            {error != null && (
                <div
                    className="flex shrink-0 items-center justify-between gap-2 border-b border-stroke-neutral-secondary bg-surface-warning-secondary px-3 py-2 text-xs"
                    role="alert"
                >
                    <p>The app could not be refreshed. What you see may be out of date.</p>

                    <Button
                        disabled={isFetching}
                        label="Retry"
                        onClick={() => void refetch()}
                        size="xs"
                        variant="outline"
                    />
                </div>
            )}

            {missingNeeds.length > 0 && (
                <p
                    className="shrink-0 border-b border-stroke-neutral-secondary bg-surface-warning-secondary px-3 py-2 text-xs"
                    role="status"
                >
                    {`Parts of this app do not work yet. Missing: ${missingNeeds.join(', ')}.`}
                </p>
            )}

            {sourceUnread && accepted && (
                <p className="shrink-0 border-b border-stroke-neutral-secondary px-3 py-2 text-xs text-content-neutral-secondary">
                    Nobody has read the source yet. Someone has to read it before the app is published.
                </p>
            )}

            <div className="min-h-0 flex-1">
                {accepted && (
                    <AppPreviewFrame builderState={builderState} frameRef={frameRef} onButtonsChange={setButtons} />
                )}

                {!accepted && sourceExists && (
                    <div className="size-full overflow-y-auto p-3">
                        <AppDraftPanel app={app} previewAppInstanceId={previewInstanceId} />
                    </div>
                )}

                {!accepted && !sourceExists && sourceDiffLoading && <AiHubViewerLoading label="Loading app..." />}

                {!accepted && !sourceExists && sourceDiffError != null && (
                    <AiHubViewerMessage message="Failed to load the app." />
                )}

                {!sourceExists && firstSourceKnown && !needsAccepted && (
                    <div className="size-full overflow-y-auto p-3">
                        <AppNeedsEditor app={app} />
                    </div>
                )}

                {!sourceExists && firstSourceKnown && needsAccepted && (
                    <AiHubViewerMessage message="This app has no screen yet." />
                )}
            </div>
        </div>
    );
};

export default AiHubByteChefAppViewer;
