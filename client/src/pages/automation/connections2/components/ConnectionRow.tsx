import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {CollapsibleContent} from '@/components/ui/collapsible';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useIsResourceOwnerOrTenantAdmin} from '@/shared/hooks/useIsResourceOwnerOrTenantAdmin';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {Connection, Tag} from '@/shared/middleware/automation/configuration';
import {
    ConnectionWorkflowUsage,
    useConnectionWorkflowsQuery,
    useDisconnectConnectionFromWorkflowMutation,
} from '@/shared/middleware/graphql';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {
    useDeleteConnectionMutation,
    useDisconnectConnectionMutation,
    useUpdateConnectionCredentialsMutation,
    useUpdateConnectionMutation,
} from '@/shared/mutations/automation/connections.mutations';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {ComponentDefinitionKeys} from '@/shared/queries/platform/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, KeyRoundIcon, Link2OffIcon, Trash2Icon} from 'lucide-react';
import {memo, useEffect, useMemo, useState} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

import {getConnectionHealth} from '../utils/connectionStatus';
import {type ConnectionWorkflowUsageI, countDistinctWorkflows, getWorkflowKey} from '../utils/connectionWorkflows';
import {runListViewTransition} from '../utils/listViewTransition';
import ConnectionRowFrame, {ConnectionCreatedDateCell, ConnectionRowComponentIcon} from './ConnectionRowFrame';
import ConnectionRowTags from './ConnectionRowTags';
import ConnectionUsageList, {getUsageLabel} from './ConnectionUsageList';
import LazyConnectionDialog, {preloadConnectionDialog} from './LazyConnectionDialog';
import {CONNECTION_ROW_AREA_CLASS_NAMES} from './connectionRowGrid';
import {
    ConnectionFixLine,
    ConnectionReconnectedLine,
    ConnectionStatusLabel,
    useHasBeenOpen,
} from './connectionRowParts';

const CONNECTION_WORKFLOWS_QUERY_KEY = ['ConnectionWorkflows'];

const DISCONNECT_PREVIEW_COUNT = 5;

interface DisconnectFromAllDescriptionProps {
    connectionWorkflows?: ConnectionWorkflowUsageI[];
    isLoading: boolean;
}

const DisconnectFromAllDescription = ({connectionWorkflows, isLoading}: DisconnectFromAllDescriptionProps) => {
    if (isLoading) {
        return <span>Checking which workflows use it…</span>;
    }

    const workflows = connectionWorkflows ?? [];
    const hasDeployment = workflows.some((connectionWorkflow) => connectionWorkflow.usage === 'DEPLOYMENT');
    const hiddenCount = workflows.length - DISCONNECT_PREVIEW_COUNT;
    const workflowCount = countDistinctWorkflows(workflows);

    return (
        <span className="flex flex-col gap-2">
            {workflows.length > 0 && (
                <span className="flex flex-col gap-1">
                    <span>
                        {`${workflowCount} ${workflowCount === 1 ? 'workflow loses' : 'workflows lose'} this connection:`}
                    </span>

                    <span className="flex flex-col">
                        {workflows.slice(0, DISCONNECT_PREVIEW_COUNT).map((connectionWorkflow) => (
                            <span
                                className="flex justify-between gap-4 text-content-neutral-primary"
                                key={`${connectionWorkflow.usage}-${connectionWorkflow.id}`}
                            >
                                <span className="min-w-0 truncate">{`${connectionWorkflow.parentName} / ${connectionWorkflow.workflowName}`}</span>

                                <span className="shrink-0 text-content-neutral-secondary">
                                    {getUsageLabel(connectionWorkflow)}
                                </span>
                            </span>
                        ))}

                        {hiddenCount > 0 && <span>{`and ${hiddenCount} more`}</span>}
                    </span>
                </span>
            )}

            <span>
                {hasDeployment
                    ? 'Deployed workflows keep running, but their steps that need this connection fail until you pick another one. '
                    : 'The editor stops using it when testing these workflows. '}
                You can’t undo this.
            </span>
        </span>
    );
};

interface ConnectionRowProps {
    arrived?: boolean;
    componentDefinitions: ComponentDefinitionBasic[];
    connection: Connection;
    /**
     * Whether the user opened or closed this row earlier in the visit. Read once when the row mounts, so a row that a
     * search hid comes back the way the user left it. Until the user chooses, the row follows `openByDefault`.
     */
    getOpenChoice: (connectionId: number) => boolean | undefined;
    /** The row sits under an app header that already shows the icon, so the row leaves the icon slot empty. */
    nested?: boolean;
    /** Remembers the user's choice for when the row mounts again. */
    onOpenChange: (connectionId: number, open: boolean) => void;
    /**
     * Opens a workflow in its project. Passed down rather than called through `useOpenInProject` in each row: that
     * hook reads the router's route context, which changes on every URL change, so every row would re-render whenever
     * the list's filter, sort or grouping changes.
     */
    onOpenWorkflow: (projectId: number, workflowUuid?: string) => void;
    /**
     * The row starts open until the user chooses. The page sets it for the first few broken connections that workflows
     * use, in the order the rows are shown when the page first loads, and for no other row.
     */
    openByDefault: boolean;
    /** The connection was broken when this visit loaded and is valid now. */
    reconnected?: boolean;
    remainingTags?: Tag[];
}

const ConnectionRow = memo(
    ({
        arrived = false,
        componentDefinitions,
        connection,
        getOpenChoice,
        nested = false,
        onOpenChange,
        onOpenWorkflow,
        openByDefault,
        reconnected = false,
        remainingTags,
    }: ConnectionRowProps) => {
        const [connectionWorkflowToDisconnect, setConnectionWorkflowToDisconnect] =
            useState<ConnectionWorkflowUsageI>();
        const [editDialogMode, setEditDialogMode] = useState<'credentials' | 'details'>();
        const [open, setOpen] = useState(
            () => (connection.id !== undefined ? getOpenChoice(connection.id) : undefined) ?? openByDefault
        );
        const [showDeleteDialog, setShowDeleteDialog] = useState(false);
        const [showDisconnectDialog, setShowDisconnectDialog] = useState(false);

        const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

        const hasConnectionDeleteScope = useHasWorkspaceScope(currentWorkspaceId, 'CONNECTION_DELETE');
        const hasConnectionEditScope = useHasWorkspaceScope(currentWorkspaceId, 'CONNECTION_EDIT');
        const isConnectionOwnerOrTenantAdmin = useIsResourceOwnerOrTenantAdmin(connection.createdBy);

        const isTenantAdmin = useIsTenantAdmin();
        const queryClient = useQueryClient();

        const {data: connectionWorkflowsData, isLoading: connectionWorkflowsLoading} = useConnectionWorkflowsQuery(
            {connectionId: String(connection.id)},
            {
                enabled: (open || showDisconnectDialog) && !!connection.active && connection.id !== undefined,
                // A row that a search hides and shows again reuses what it loaded; a disconnect refetches explicitly.
                staleTime: 30_000,
            }
        );

        const deleteDialogMounted = useHasBeenOpen(showDeleteDialog);
        const disconnectDialogMounted = useHasBeenOpen(showDisconnectDialog);
        const disconnectFromWorkflowDialogMounted = useHasBeenOpen(!!connectionWorkflowToDisconnect);

        const invalidateConnectionQueries = () => {
            void queryClient.invalidateQueries({queryKey: ComponentDefinitionKeys.componentDefinitions});
            void queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});
            void queryClient.invalidateQueries({queryKey: ConnectionKeys.connectionTags});
        };

        const deleteConnectionMutation = useDeleteConnectionMutation({
            onSuccess: () => {
                invalidateConnectionQueries();

                setShowDeleteDialog(false);

                toast(`Deleted ${connection.name}.`);
            },
        });

        const disconnectConnectionMutation = useDisconnectConnectionMutation({
            onError: () => {
                setShowDisconnectDialog(false);
            },
            onSuccess: () => {
                invalidateConnectionQueries();

                void queryClient.invalidateQueries({queryKey: CONNECTION_WORKFLOWS_QUERY_KEY});

                setShowDisconnectDialog(false);

                toast(`Disconnected ${connection.name} from every workflow.`);
            },
        });

        const disconnectConnectionFromWorkflowMutation = useDisconnectConnectionFromWorkflowMutation({
            onSettled: () => {
                setConnectionWorkflowToDisconnect(undefined);
            },
            onSuccess: () => {
                void queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});
                void queryClient.invalidateQueries({queryKey: CONNECTION_WORKFLOWS_QUERY_KEY});

                toast(`Disconnected ${connection.name} from ${connectionWorkflowToDisconnect?.workflowName}.`);
            },
        });

        const componentDefinition = useMemo(
            () =>
                componentDefinitions
                    .filter((definition) => definition.name === connection.componentName)
                    .reduce<ComponentDefinitionBasic | undefined>(
                        (latest, definition) => (!latest || definition.version > latest.version ? definition : latest),
                        undefined
                    ),
            [componentDefinitions, connection.componentName]
        );

        const connectionWorkflows = useMemo<ConnectionWorkflowUsageI[] | undefined>(
            () =>
                connectionWorkflowsData?.connectionWorkflows.map((connectionWorkflow) => ({
                    id: connectionWorkflow.id,
                    onOpenClick: connectionWorkflow.workflowUuid
                        ? () =>
                              onOpenWorkflow(
                                  Number(connectionWorkflow.projectId),
                                  connectionWorkflow.workflowUuid ?? undefined
                              )
                        : undefined,
                    openLabel: 'Open in project',
                    parentName: connectionWorkflow.projectName,
                    usage: connectionWorkflow.usage,
                    version: connectionWorkflow.projectVersion,
                    workflowKey: getWorkflowKey(
                        String(connectionWorkflow.projectId),
                        connectionWorkflow.workflowName,
                        connectionWorkflow.workflowUuid
                    ),
                    workflowName: connectionWorkflow.workflowName,
                })),
            [connectionWorkflowsData, onOpenWorkflow]
        );

        const health = getConnectionHealth(connection);

        const canDelete = hasConnectionDeleteScope && isConnectionOwnerOrTenantAdmin;
        const canEdit = hasConnectionEditScope && isConnectionOwnerOrTenantAdmin;
        const canDisconnect = isTenantAdmin && health.inUse;

        const componentTitle = componentDefinition?.title || connection.componentName;

        const hasTags = (connection.tags?.length ?? 0) > 0;

        const expandVerb = open ? 'Hide' : 'Show';

        const expandLabel = `${expandVerb} the workflows that use ${connection.name}`;

        // Only a connection that a workflow uses has something to open; an unused one shows everything on its row.
        const isExpandable = health.inUse;

        // Opening and closing run as a view transition, so the card unfolds and the rows below glide out of its way.
        const handleOpenChange = (nextOpen: boolean) => {
            if (connection.id !== undefined) {
                onOpenChange(connection.id, nextOpen);
            }

            runListViewTransition(() => setOpen(nextOpen));
        };

        const handleDeleteConfirm = () => {
            if (connection.id) {
                deleteConnectionMutation.mutate(connection.id);
            }
        };

        const handleDisconnectFromAllConfirm = () => {
            if (connection.id) {
                disconnectConnectionMutation.mutate(connection.id);
            }
        };

        const handleDisconnectFromWorkflowConfirm = () => {
            if (connection.id && connectionWorkflowToDisconnect) {
                disconnectConnectionFromWorkflowMutation.mutate({
                    connectionId: String(connection.id),
                    id: connectionWorkflowToDisconnect.id,
                    usage:
                        connectionWorkflowToDisconnect.usage === 'DEPLOYMENT'
                            ? ConnectionWorkflowUsage.Deployment
                            : ConnectionWorkflowUsage.Editor,
                });
            }
        };

        useEffect(() => {
            if (!arrived || !isExpandable) {
                return;
            }

            if (connection.id !== undefined) {
                onOpenChange(connection.id, true);
            }

            setOpen(true);
        }, [arrived, connection.id, isExpandable, onOpenChange]);

        return (
            <ConnectionRowFrame
                arrived={arrived}
                connectionId={connection.id}
                details={
                    <>
                        {health.credentialsInvalid && (
                            <ConnectionFixLine
                                canReconnect={canEdit}
                                failingWorkflows={connectionWorkflows}
                                inUse={health.inUse}
                                listShown={open}
                                onDeleteClick={canDelete ? () => setShowDeleteDialog(true) : undefined}
                                onReconnectClick={() => setEditDialogMode('credentials')}
                            />
                        )}

                        {reconnected && !health.credentialsInvalid && (
                            <ConnectionReconnectedLine connectionWorkflows={connectionWorkflows} inUse={health.inUse} />
                        )}

                        {isExpandable && (
                            <CollapsibleContent className="pr-3 pb-3 pl-12">
                                <ConnectionUsageList
                                    connectionName={connection.name}
                                    connectionWorkflows={connectionWorkflows}
                                    credentialsInvalid={health.credentialsInvalid}
                                    isLoading={connectionWorkflowsLoading}
                                    onDisconnectClick={isTenantAdmin ? setConnectionWorkflowToDisconnect : undefined}
                                />
                            </CollapsibleContent>
                        )}
                    </>
                }
                dialogs={
                    <>
                        {deleteDialogMounted && (
                            <AlertDialog
                                confirmLabel="Delete connection"
                                description="No workflow uses it, so nothing breaks. You can’t undo this."
                                isPending={deleteConnectionMutation.isPending}
                                onCancel={() => setShowDeleteDialog(false)}
                                onConfirm={handleDeleteConfirm}
                                open={showDeleteDialog}
                                title={`Delete ${connection.name}?`}
                            />
                        )}

                        {disconnectDialogMounted && (
                            <AlertDialog
                                confirmIcon={<Link2OffIcon />}
                                confirmLabel="Disconnect from all"
                                description={
                                    <DisconnectFromAllDescription
                                        connectionWorkflows={connectionWorkflows}
                                        isLoading={connectionWorkflowsLoading}
                                    />
                                }
                                isPending={disconnectConnectionMutation.isPending}
                                onCancel={() => setShowDisconnectDialog(false)}
                                onConfirm={handleDisconnectFromAllConfirm}
                                open={showDisconnectDialog}
                                title={`Disconnect ${connection.name} from every workflow?`}
                            />
                        )}

                        {disconnectFromWorkflowDialogMounted && (
                            <AlertDialog
                                confirmIcon={<Link2OffIcon />}
                                confirmLabel="Disconnect"
                                description={
                                    connectionWorkflowToDisconnect?.usage === 'DEPLOYMENT'
                                        ? 'The deployed workflow keeps running without this connection, so its steps that need it fail until you pick another one.'
                                        : 'The workflow editor stops using this connection when testing the workflow.'
                                }
                                isPending={disconnectConnectionFromWorkflowMutation.isPending}
                                onCancel={() => setConnectionWorkflowToDisconnect(undefined)}
                                onConfirm={handleDisconnectFromWorkflowConfirm}
                                open={!!connectionWorkflowToDisconnect}
                                title={`Disconnect ${connection.name} from “${connectionWorkflowToDisconnect?.workflowName}”?`}
                            />
                        )}

                        {editDialogMode && (
                            <LazyConnectionDialog
                                componentDefinitions={componentDefinitions}
                                connection={connection}
                                connectionPropertiesEditable
                                connectionTagsQueryKey={ConnectionKeys.connectionTags}
                                connectionsQueryKey={ConnectionKeys.connections}
                                onClose={() => setEditDialogMode(undefined)}
                                startInCredentialsMode={editDialogMode === 'credentials'}
                                title={
                                    editDialogMode === 'credentials'
                                        ? `Reconnect ${connection.name}`
                                        : `Edit ${connection.name}`
                                }
                                useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                                useUpdateConnectionCredentialsMutation={
                                    canEdit ? useUpdateConnectionCredentialsMutation : undefined
                                }
                                useUpdateConnectionMutation={useUpdateConnectionMutation}
                            />
                        )}
                    </>
                }
                expandLabel={expandLabel}
                isExpandable={isExpandable}
                onOpenChange={handleOpenChange}
                open={open}
            >
                <div className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 items-center gap-2')}>
                    <ConnectionRowComponentIcon
                        componentIcon={componentDefinition?.icon}
                        componentTitle={componentTitle}
                        nested={nested}
                    />

                    <span className="truncate text-sm font-medium" title={connection.name}>
                        {connection.name}
                    </span>
                </div>

                <div className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.tags, nested && '@max-4xl/connections:pl-7')}>
                    {hasTags && <span className="sr-only">Tags: </span>}

                    {connection.id !== undefined && (
                        <ConnectionRowTags
                            connectionId={connection.id}
                            connectionName={connection.name}
                            editable={canEdit}
                            remainingTags={remainingTags}
                            tags={connection.tags ?? []}
                        />
                    )}
                </div>

                <div className={CONNECTION_ROW_AREA_CLASS_NAMES.status}>
                    <ConnectionStatusLabel health={health} />
                </div>

                <ConnectionCreatedDateCell createdBy={connection.createdBy} createdDate={connection.createdDate} />

                <div className={CONNECTION_ROW_AREA_CLASS_NAMES.menu}>
                    {(canEdit || canDisconnect || canDelete) && (
                        <DropdownMenu
                            onOpenChange={(menuOpen) => {
                                if (menuOpen) {
                                    preloadConnectionDialog();
                                }
                            }}
                        >
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`Actions for ${connection.name}`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end" className="w-60">
                                {canEdit && (
                                    <DropdownMenuItem
                                        icon={<EditIcon />}
                                        label="Edit"
                                        onClick={() => setEditDialogMode('details')}
                                    />
                                )}

                                {health.credentialsInvalid && canEdit && (
                                    <DropdownMenuItem
                                        icon={<KeyRoundIcon />}
                                        label="Reconnect"
                                        onClick={() => setEditDialogMode('credentials')}
                                    />
                                )}

                                {canEdit && (canDisconnect || canDelete) && <DropdownMenuSeparator />}

                                {canDisconnect && (
                                    <DropdownMenuItem
                                        icon={<Link2OffIcon />}
                                        label="Disconnect from all workflows"
                                        onClick={() => setShowDisconnectDialog(true)}
                                    />
                                )}

                                {canDelete && (
                                    <DropdownMenuItem
                                        disabled={health.inUse}
                                        icon={<Trash2Icon />}
                                        label="Delete"
                                        onClick={() => setShowDeleteDialog(true)}
                                        variant="destructive"
                                    />
                                )}

                                {canDelete && health.inUse && (
                                    <p className="px-2 pt-0.5 pb-1.5 pl-8 text-xs text-content-neutral-secondary">
                                        Disconnect it from all workflows before deleting it.
                                    </p>
                                )}
                            </DropdownMenuContent>
                        </DropdownMenu>
                    )}
                </div>
            </ConnectionRowFrame>
        );
    }
);

ConnectionRow.displayName = 'ConnectionRow';

export default ConnectionRow;
