import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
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
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useQueryClient} from '@tanstack/react-query';
import {format} from 'date-fns';
import {
    CircleCheckIcon,
    ComponentIcon,
    EditIcon,
    EllipsisVerticalIcon,
    KeyRoundIcon,
    Link2OffIcon,
    Trash2Icon,
    TriangleAlertIcon,
} from 'lucide-react';
import {memo, useMemo, useState} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

import {type ConnectionHealthI, getConnectionHealth} from '../utils/connectionStatus';
import {type ConnectionWorkflowUsageI, countDistinctWorkflows, getWorkflowKey} from '../utils/connectionWorkflows';
import {runListViewTransition} from '../utils/listViewTransition';
import ConnectionRowTags from './ConnectionRowTags';
import ConnectionUsageList, {getUsageLabel} from './ConnectionUsageList';
import LazyConnectionDialog, {preloadConnectionDialog} from './LazyConnectionDialog';
import {CONNECTION_ROW_AREA_CLASS_NAMES, CONNECTION_ROW_GRID_CLASS_NAME} from './connectionRowGrid';

const CONNECTION_WORKFLOWS_QUERY_KEY = ['ConnectionWorkflows'];

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', 'textarea', '[role="dialog"]'];

const CREATED_DATE_FORMAT = 'MMM d, yyyy';

const CREATED_DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

const DISCONNECT_PREVIEW_COUNT = 5;

const ConnectionStatusLabel = ({health}: {health: ConnectionHealthI}) => {
    if (health.credentialsInvalid) {
        return (
            <span className="inline-flex items-center gap-1.5 text-sm font-medium whitespace-nowrap text-content-destructive-primary">
                <span className="sr-only">Status: </span>

                <TriangleAlertIcon aria-hidden="true" className="size-4" />

                <span>Credentials invalid</span>
            </span>
        );
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span
                    className={twMerge(
                        'inline-flex cursor-default items-center gap-2 text-sm whitespace-nowrap',
                        health.inUse ? 'text-content-neutral-primary' : 'text-content-neutral-secondary'
                    )}
                >
                    <span className="sr-only">Status: </span>

                    <span
                        aria-hidden="true"
                        className={twMerge(
                            'size-2 rounded-full',
                            health.inUse
                                ? 'bg-content-success-primary'
                                : 'border-[1.5px] border-content-neutral-secondary'
                        )}
                    />

                    {health.inUse ? 'In use' : 'Unused'}
                </span>
            </TooltipTrigger>

            <TooltipContent className="max-w-64">
                {health.inUse
                    ? 'A deployed or tested workflow uses this connection.'
                    : 'No workflow uses this connection. You can delete it.'}
            </TooltipContent>
        </Tooltip>
    );
};

interface ConnectionFixLineProps {
    canReconnect: boolean;
    failingWorkflows?: ConnectionWorkflowUsageI[];
    inUse: boolean;
    listShown: boolean;
    onDeleteClick: () => void;
    onReconnectClick: () => void;
}

/** What a broken connection breaks, and the way out, right under the row instead of behind a click. */
const getFixMessage = (inUse: boolean, listShown: boolean, failingWorkflows?: ConnectionWorkflowUsageI[]) => {
    if (!inUse) {
        return 'The saved credentials were rejected, and no workflow uses this connection. Reconnect it, or delete it.';
    }

    const failingWorkflowCount = countDistinctWorkflows(failingWorkflows ?? []);

    if (failingWorkflowCount) {
        const workflows = failingWorkflowCount === 1 ? 'The workflow' : `The ${failingWorkflowCount} workflows`;

        return `The saved credentials were rejected. ${workflows} ${listShown ? 'below ' : ''}fail until it is reconnected.`;
    }

    return 'The saved credentials were rejected. Workflows that use this connection fail until it is reconnected.';
};

const ConnectionFixLine = ({
    canReconnect,
    failingWorkflows,
    inUse,
    listShown,
    onDeleteClick,
    onReconnectClick,
}: ConnectionFixLineProps) => (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-2 pr-3 pb-3 pl-12" data-interactive>
        <p className="min-w-0 flex-1 basis-64 text-sm text-content-neutral-secondary">
            {getFixMessage(inUse, listShown, failingWorkflows)}

            {!canReconnect && ' Only the person who created it, or an admin, can reconnect it.'}
        </p>

        <div className="flex items-center gap-2">
            {!inUse && (
                <Button icon={<Trash2Icon />} label="Delete" onClick={onDeleteClick} size="sm" variant="ghost" />
            )}

            {canReconnect && (
                <Button
                    icon={<KeyRoundIcon />}
                    label="Reconnect"
                    onClick={onReconnectClick}
                    onFocus={preloadConnectionDialog}
                    onPointerEnter={preloadConnectionDialog}
                    size="sm"
                />
            )}
        </div>
    </div>
);

interface ConnectionReconnectedLineProps {
    connectionWorkflows?: ConnectionWorkflowUsageI[];
    inUse: boolean;
}

const getReconnectedMessage = (inUse: boolean, connectionWorkflows?: ConnectionWorkflowUsageI[]) => {
    if (!inUse) {
        return 'Reconnected. No workflow uses it yet.';
    }

    if (!connectionWorkflows?.length) {
        return 'Reconnected. Workflows that use it can run again.';
    }

    const [firstWorkflow] = connectionWorkflows;
    const otherWorkflowCount = countDistinctWorkflows(connectionWorkflows) - 1;

    if (otherWorkflowCount === 0) {
        return `Reconnected. “${firstWorkflow.workflowName}” can run again.`;
    }

    return `Reconnected. “${firstWorkflow.workflowName}” and ${otherWorkflowCount} more ${otherWorkflowCount === 1 ? 'workflow' : 'workflows'} can run again.`;
};

/**
 * Takes the fix line's place once a broken connection is valid again, so the problem visibly resolves where the user
 * was looking, and names what runs again. It is a status message, so a screen reader hears the fix as well.
 */
const ConnectionReconnectedLine = ({connectionWorkflows, inUse}: ConnectionReconnectedLineProps) => (
    <p
        className="flex items-center gap-2 pr-3 pb-3 pl-12 text-sm text-content-success-primary motion-safe:animate-in motion-safe:duration-500 motion-safe:fade-in motion-safe:slide-in-from-top-1"
        role="status"
    >
        <CircleCheckIcon aria-hidden="true" className="size-4 flex-none" />

        <span className="min-w-0">{getReconnectedMessage(inUse, connectionWorkflows)}</span>
    </p>
);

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

/**
 * Whether a dialog has ever been open. A row renders its dialogs only from then on, so a list of closed rows does not
 * build three dialogs per row, and a dialog that has been shown stays mounted so it can animate closed.
 */
const useHasBeenOpen = (open: boolean) => {
    const [hasBeenOpen, setHasBeenOpen] = useState(open);

    if (open && !hasBeenOpen) {
        setHasBeenOpen(true);
    }

    return hasBeenOpen;
};

interface ConnectionRowProps {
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

        const currentUserLogin = useAuthenticationStore((state) => state.account?.login);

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

        const canReplaceCredentials =
            isTenantAdmin || (!!connection.createdBy && connection.createdBy === currentUserLogin);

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

        return (
            <li
                className="border-b border-stroke-neutral-secondary bg-background last:border-b-0"
                data-connection-row
                style={{viewTransitionName: `connection-${connection.id}`}}
            >
                <Collapsible onOpenChange={handleOpenChange} open={open}>
                    <div
                        className={twMerge(
                            'group/row transition-colors',
                            open && isExpandable
                                ? 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                                : 'hover:bg-surface-neutral-primary-hover'
                        )}
                    >
                        <div
                            className={twMerge(
                                CONNECTION_ROW_GRID_CLASS_NAME,
                                'min-h-12 py-2 @4xl/connections:py-1.5',
                                isExpandable && 'cursor-pointer'
                            )}
                            onClick={
                                isExpandable
                                    ? (event) => {
                                          if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                              handleOpenChange(!open);
                                          }
                                      }
                                    : undefined
                            }
                            role="presentation"
                        >
                            <div className={CONNECTION_ROW_AREA_CLASS_NAMES.expand}>
                                {isExpandable && <ListItemExpandButton className="mr-0" label={expandLabel} />}
                            </div>

                            <div
                                className={twMerge(
                                    CONNECTION_ROW_AREA_CLASS_NAMES.name,
                                    'flex min-w-0 items-center gap-2'
                                )}
                            >
                                {nested ? (
                                    <span aria-hidden="true" className="size-5 flex-none" />
                                ) : (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <span aria-label={componentTitle} className="flex-none" role="img">
                                                {componentDefinition?.icon ? (
                                                    <LazyLoadSVG
                                                        className="size-5"
                                                        preloader={<ComponentIcon className="size-5" />}
                                                        src={componentDefinition.icon}
                                                    />
                                                ) : (
                                                    <ComponentIcon className="size-5" />
                                                )}
                                            </span>
                                        </TooltipTrigger>

                                        <TooltipContent>{componentTitle}</TooltipContent>
                                    </Tooltip>
                                )}

                                <span className="truncate text-sm font-medium" title={connection.name}>
                                    {connection.name}
                                </span>
                            </div>

                            <div
                                className={twMerge(
                                    CONNECTION_ROW_AREA_CLASS_NAMES.tags,
                                    nested && '@max-4xl/connections:pl-7'
                                )}
                            >
                                {hasTags && <span className="sr-only">Tags: </span>}

                                {connection.id !== undefined && (
                                    <ConnectionRowTags
                                        connectionId={connection.id}
                                        connectionName={connection.name}
                                        remainingTags={remainingTags}
                                        tags={connection.tags ?? []}
                                    />
                                )}
                            </div>

                            <div className={CONNECTION_ROW_AREA_CLASS_NAMES.status}>
                                <ConnectionStatusLabel health={health} />
                            </div>

                            <div className={CONNECTION_ROW_AREA_CLASS_NAMES.date}>
                                {connection.createdDate && (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <span
                                                className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                                data-interactive
                                            >
                                                <span className="sr-only">Created </span>

                                                {format(connection.createdDate, CREATED_DATE_FORMAT)}
                                            </span>
                                        </TooltipTrigger>

                                        <TooltipContent>
                                            {`Created ${format(connection.createdDate, CREATED_DATE_TIME_FORMAT)}`}

                                            {connection.createdBy && ` by ${connection.createdBy}`}
                                        </TooltipContent>
                                    </Tooltip>
                                )}
                            </div>

                            <div className={CONNECTION_ROW_AREA_CLASS_NAMES.menu}>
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
                                        <DropdownMenuItem
                                            icon={<EditIcon />}
                                            label="Edit"
                                            onClick={() => setEditDialogMode('details')}
                                        />

                                        {health.credentialsInvalid && canReplaceCredentials && (
                                            <DropdownMenuItem
                                                icon={<KeyRoundIcon />}
                                                label="Reconnect"
                                                onClick={() => setEditDialogMode('credentials')}
                                            />
                                        )}

                                        <DropdownMenuSeparator />

                                        {health.inUse && (
                                            <DropdownMenuItem
                                                icon={<Link2OffIcon />}
                                                label="Disconnect from all workflows"
                                                onClick={() => setShowDisconnectDialog(true)}
                                            />
                                        )}

                                        <DropdownMenuItem
                                            disabled={health.inUse}
                                            icon={<Trash2Icon />}
                                            label="Delete"
                                            onClick={() => setShowDeleteDialog(true)}
                                            variant="destructive"
                                        />

                                        {health.inUse && (
                                            <p className="px-2 pt-0.5 pb-1.5 pl-8 text-xs text-content-neutral-secondary">
                                                Disconnect it from all workflows before deleting it.
                                            </p>
                                        )}
                                    </DropdownMenuContent>
                                </DropdownMenu>
                            </div>
                        </div>

                        {health.credentialsInvalid && (
                            <ConnectionFixLine
                                canReconnect={canReplaceCredentials}
                                failingWorkflows={connectionWorkflows}
                                inUse={health.inUse}
                                listShown={open}
                                onDeleteClick={() => setShowDeleteDialog(true)}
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
                    </div>
                </Collapsible>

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
                            canReplaceCredentials ? useUpdateConnectionCredentialsMutation : undefined
                        }
                        useUpdateConnectionMutation={useUpdateConnectionMutation}
                    />
                )}
            </li>
        );
    }
);

ConnectionRow.displayName = 'ConnectionRow';

export default ConnectionRow;
