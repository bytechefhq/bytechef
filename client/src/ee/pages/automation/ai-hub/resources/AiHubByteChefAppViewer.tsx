import Button from '@/components/Button/Button';
import AiHubOpenInFullViewLink from '@/ee/pages/automation/ai-hub/AiHubOpenInFullViewLink';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import getAiHubResourceLoadState from '@/ee/pages/automation/ai-hub/resources/getAiHubResourceLoadState';
import {useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import AppDraftPanel from '@/pages/automation/apps/components/AppDraftPanel';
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

type BuilderStateType = ByteChefAppBuilderStateQuery['byteChefAppBuilderState'];

const BUILD_TOOL_NAME = 'buildByteChefAppUi';

const toSorted = (values: readonly string[]) => [...values].sort();

const getFrameKey = ({acceptedSourceSha256, missingNeeds, previewInstanceId, tables, workflows}: BuilderStateType) =>
    JSON.stringify([
        previewInstanceId,
        acceptedSourceSha256,
        toSorted(missingNeeds),
        toSorted(
            tables.map(({columns, key, operations, ownerColumn, serverSetColumns, tableName, writableColumns}) =>
                JSON.stringify([
                    key,
                    tableName,
                    ownerColumn,
                    toSorted(columns.map(({name, type}) => JSON.stringify([name, type]))),
                    toSorted(operations),
                    toSorted(serverSetColumns),
                    toSorted(writableColumns),
                ])
            )
        ),
        toSorted(workflows.map(({inputSchema, key, outputSchema}) => JSON.stringify([key, inputSchema, outputSchema]))),
    ]);

const AiHubByteChefAppViewer = ({resourceId}: AiHubResourceViewerProps) => {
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

    const canManage = development && !!scopesData?.myWorkspaceScopes?.includes(APP_MANAGE_SCOPE);

    const {data, error, failureReason, isLoading} = useByteChefAppBuilderStateQuery(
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
        {enabled: canManage && builderState?.draftAccepted === false}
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
        previewInstanceId,
        projectId,
        sourceUndoable,
        sourceUnread,
    } = builderState;

    const draftShown = !draftAccepted && sourceDiffData?.byteChefAppSourceDiff != null;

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
                    <Button
                        disabled={
                            buildRunning ||
                            !acceptedSourceSha256 ||
                            !sourceUndoable ||
                            undoByteChefAppSourceMutation.isPending
                        }
                        icon={<Undo2Icon />}
                        label="Undo"
                        onClick={handleUndo}
                        size="sm"
                        variant="outline"
                    />

                    <AiHubOpenInFullViewLink to={getAppPath({id: appId, projectId})} />
                </div>
            </header>

            {missingNeeds.length > 0 && (
                <p
                    className="shrink-0 border-b border-stroke-neutral-secondary bg-surface-warning-secondary px-3 py-2 text-xs"
                    role="status"
                >
                    {`Parts of this app do not work yet. Missing: ${missingNeeds.join(', ')}.`}
                </p>
            )}

            {sourceUnread && !draftShown && (
                <p className="shrink-0 border-b border-stroke-neutral-secondary px-3 py-2 text-xs text-content-neutral-secondary">
                    Nobody has read the source yet. Someone has to read it before the app is published.
                </p>
            )}

            <div className="min-h-0 flex-1">
                {draftShown && (
                    <div className="size-full overflow-y-auto p-3">
                        <AppDraftPanel
                            app={{id: appId, kind: AppKind.Bytechef, projectId, workspaceId: String(workspaceId)}}
                            previewAppInstanceId={previewInstanceId}
                        />
                    </div>
                )}

                {!draftShown && acceptedSourceSha256 && (
                    <iframe
                        className="size-full border-0"
                        key={getFrameKey(builderState)}
                        src={`/app-viewer.html?instance=${previewInstanceId}&mode=preview`}
                        title={`Preview of ${name}`}
                    />
                )}

                {!draftShown && !acceptedSourceSha256 && sourceDiffLoading && (
                    <AiHubViewerLoading label="Loading app..." />
                )}

                {!draftShown && !acceptedSourceSha256 && !sourceDiffLoading && (
                    <AiHubViewerMessage
                        message={sourceDiffError ? 'Failed to load the app.' : 'This app has no screen yet.'}
                    />
                )}
            </div>
        </div>
    );
};

export default AiHubByteChefAppViewer;
