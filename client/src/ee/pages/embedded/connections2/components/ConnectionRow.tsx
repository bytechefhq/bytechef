import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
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
import ConnectedUserConnectionDialogs from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/ConnectedUserConnectionDialogs';
import {getConnectedUserConnectionPermissions} from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connectedUserConnectionPermissions';
import ConnectionOriginBadge from '@/ee/pages/embedded/connections/components/connection-list/ConnectionOriginBadge';
import {Connection, ConnectionOriginEnum, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {ConnectedUserIntegrationInstance} from '@/ee/shared/middleware/embedded/connected-user';
import {useUpdateConnectionTagsMutation} from '@/ee/shared/mutations/embedded/connectionTags.mutations';
import {
    useDeleteConnectionMutation,
    useUpdateConnectionCredentialsMutation,
    useUpdateConnectionMutation,
} from '@/ee/shared/mutations/embedded/connections.mutations';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/ee/shared/queries/embedded/connections.queries';
import {ConnectionRowTagList} from '@/pages/automation/connections2/components/ConnectionRowTags';
import ConnectionUsageList from '@/pages/automation/connections2/components/ConnectionUsageList';
import LazyConnectionDialog, {
    preloadConnectionDialog,
} from '@/pages/automation/connections2/components/LazyConnectionDialog';
import {
    CONNECTION_ROW_AREA_CLASS_NAMES,
    CONNECTION_ROW_GRID_CLASS_NAME,
} from '@/pages/automation/connections2/components/connectionRowGrid';
import {
    ConnectionFixLine,
    ConnectionReconnectedLine,
    ConnectionStatusLabel,
    useHasBeenOpen,
} from '@/pages/automation/connections2/components/connectionRowParts';
import {getConnectionHealth} from '@/pages/automation/connections2/utils/connectionStatus';
import {type ConnectionWorkflowUsageI, getWorkflowKey} from '@/pages/automation/connections2/utils/connectionWorkflows';
import {runListViewTransition} from '@/pages/automation/connections2/utils/listViewTransition';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {
    IntegrationConnectionWorkflowParentType,
    useIntegrationConnectionWorkflowsQuery,
} from '@/shared/middleware/graphql';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {ComponentDefinitionKeys} from '@/shared/queries/platform/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {format} from 'date-fns';
import {ComponentIcon, EditIcon, EllipsisVerticalIcon, KeyRoundIcon, Trash2Icon} from 'lucide-react';
import {memo, useMemo, useState} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', 'textarea', '[role="dialog"]'];

const CREATED_DATE_FORMAT = 'MMM d, yyyy';

const CREATED_DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface ConnectionRowProps {
    componentDefinitions: ComponentDefinitionBasic[];
    connectedUserId?: number;
    connection: Connection;
    getOpenChoice: (connectionId: number) => boolean | undefined;
    nested?: boolean;
    onOpenChange: (connectionId: number, open: boolean) => void;
    onOpenWorkflow: (integrationId: number, workflowUuid: string) => void;
    provisionedIntegrationInstance?: ConnectedUserIntegrationInstance;
    reconnected?: boolean;
    remainingTags?: Tag[];
}

const ConnectionRow = memo(
    ({
        componentDefinitions,
        connectedUserId,
        connection,
        getOpenChoice,
        nested = false,
        onOpenChange,
        onOpenWorkflow,
        provisionedIntegrationInstance,
        reconnected = false,
        remainingTags,
    }: ConnectionRowProps) => {
        const [connectedUserCredentialsDialogOpen, setConnectedUserCredentialsDialogOpen] = useState(false);
        const [editDialogMode, setEditDialogMode] = useState<'credentials' | 'details'>();
        const [open, setOpen] = useState(
            () => (connection.id !== undefined ? getOpenChoice(connection.id) : undefined) ?? false
        );
        const [showDeleteDialog, setShowDeleteDialog] = useState(false);

        const queryClient = useQueryClient();

        const connectedUserView = connectedUserId !== undefined;
        const connectedUserOwned = connectedUserView && connection.origin !== ConnectionOriginEnum.Internal;

        const health = getConnectionHealth(connection);

        const isExpandable = health.inUse && !connectedUserOwned;

        const {data: connectionWorkflowsData, isLoading: connectionWorkflowsLoading} =
            useIntegrationConnectionWorkflowsQuery(
                {connectionId: String(connection.id)},
                {enabled: open && isExpandable && connection.id !== undefined, staleTime: 30_000}
            );

        const deleteDialogMounted = useHasBeenOpen(showDeleteDialog && !connectedUserOwned);

        const deleteConnectionMutation = useDeleteConnectionMutation({
            onSuccess: () => {
                void queryClient.invalidateQueries({queryKey: ComponentDefinitionKeys.componentDefinitions});
                void queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});
                void queryClient.invalidateQueries({queryKey: ConnectionKeys.connectionTags});

                setShowDeleteDialog(false);

                toast(`Deleted ${connection.name}.`);
            },
        });

        const updateConnectionTagsMutation = useUpdateConnectionTagsMutation({
            onSuccess: () => {
                void queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});
                void queryClient.invalidateQueries({queryKey: ConnectionKeys.connectionTags});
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
                connectionWorkflowsData?.integrationConnectionWorkflows.map((connectionWorkflow) => {
                    const parentConnectedUser =
                        connectionWorkflow.parentType === IntegrationConnectionWorkflowParentType.ConnectedUser;

                    const workflowUuid = connectionWorkflow.workflowUuid;

                    return {
                        id: connectionWorkflow.id,
                        onOpenClick:
                            !parentConnectedUser && workflowUuid
                                ? () => onOpenWorkflow(Number(connectionWorkflow.parentId), workflowUuid)
                                : undefined,
                        parentConnectedUser,
                        parentName: connectionWorkflow.parentName,
                        usage: connectionWorkflow.usage,
                        version: parentConnectedUser ? undefined : connectionWorkflow.parentVersion,
                        workflowKey: getWorkflowKey(
                            `${connectionWorkflow.parentType}:${connectionWorkflow.parentId}`,
                            connectionWorkflow.workflowName,
                            workflowUuid
                        ),
                        workflowName: connectionWorkflow.workflowName,
                    };
                }),
            [connectionWorkflowsData, onOpenWorkflow]
        );

        const {credentialsEditable, deletable} = getConnectedUserConnectionPermissions(
            connection,
            provisionedIntegrationInstance
        );

        const connectedUserDeletable =
            connectedUserOwned && deletable && connection.origin === ConnectionOriginEnum.Provisioned;

        const canReconnect = connectedUserOwned ? credentialsEditable : true;
        const canDelete = connectedUserOwned ? connectedUserDeletable : true;
        const canEditDetails = !connectedUserOwned;

        const componentTitle = componentDefinition?.title || connection.componentName;

        const hasTags = (connection.tags?.length ?? 0) > 0;

        const expandLabel = `${open ? 'Hide' : 'Show'} the workflows that use ${connection.name}`;

        const hasMenu =
            canEditDetails || (canReconnect && (connectedUserOwned || health.credentialsInvalid)) || canDelete;

        const handleOpenChange = (nextOpen: boolean) => {
            if (connection.id !== undefined) {
                onOpenChange(connection.id, nextOpen);
            }

            runListViewTransition(() => setOpen(nextOpen));
        };

        const handleReconnectClick = () => {
            if (connectedUserOwned) {
                setConnectedUserCredentialsDialogOpen(true);
            } else {
                setEditDialogMode('credentials');
            }
        };

        const handleDeleteConfirm = () => {
            if (connection.id) {
                deleteConnectionMutation.mutate(connection.id);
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
                            'group/list-row transition-colors',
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

                                {connectedUserView ? (
                                    <ConnectionOriginBadge origin={connection.origin} />
                                ) : (
                                    connection.shared && (
                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                <Badge
                                                    className="flex-none"
                                                    label="Shared"
                                                    styleType="secondary-outline"
                                                    weight="semibold"
                                                />
                                            </TooltipTrigger>

                                            <TooltipContent>
                                                Every connected user in this environment can use this connection
                                            </TooltipContent>
                                        </Tooltip>
                                    )
                                )}
                            </div>

                            <div
                                className={twMerge(
                                    CONNECTION_ROW_AREA_CLASS_NAMES.tags,
                                    nested && '@max-4xl/connections:pl-7'
                                )}
                            >
                                {hasTags && <span className="sr-only">Tags: </span>}

                                {connection.id !== undefined && (
                                    <ConnectionRowTagList
                                        connectionId={connection.id}
                                        connectionName={connection.name}
                                        editable={!connectedUserOwned}
                                        remainingTags={remainingTags}
                                        tags={connection.tags ?? []}
                                        updateTagsMutation={updateConnectionTagsMutation}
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
                                {hasMenu && (
                                    <DropdownMenu
                                        onOpenChange={(menuOpen) => {
                                            if (menuOpen && !connectedUserOwned) {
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
                                            {canEditDetails && (
                                                <DropdownMenuItem
                                                    icon={<EditIcon />}
                                                    label="Edit"
                                                    onClick={() => setEditDialogMode('details')}
                                                />
                                            )}

                                            {canReconnect && (connectedUserOwned || health.credentialsInvalid) && (
                                                <DropdownMenuItem
                                                    icon={<KeyRoundIcon />}
                                                    label={connectedUserOwned ? 'Edit credentials' : 'Reconnect'}
                                                    onClick={handleReconnectClick}
                                                />
                                            )}

                                            {canDelete && (
                                                <>
                                                    {(canEditDetails || canReconnect) && <DropdownMenuSeparator />}

                                                    <DropdownMenuItem
                                                        icon={<Trash2Icon />}
                                                        label="Delete"
                                                        onClick={() => setShowDeleteDialog(true)}
                                                        variant="destructive"
                                                    />
                                                </>
                                            )}
                                        </DropdownMenuContent>
                                    </DropdownMenu>
                                )}
                            </div>
                        </div>

                        {health.credentialsInvalid && (
                            <ConnectionFixLine
                                canReconnect={canReconnect}
                                failingWorkflows={connectionWorkflows}
                                inUse={health.inUse}
                                listShown={open}
                                onDeleteClick={canDelete ? () => setShowDeleteDialog(true) : undefined}
                                onReconnectClick={handleReconnectClick}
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
                                    parentLabel="Integration"
                                />
                            </CollapsibleContent>
                        )}
                    </div>
                </Collapsible>

                {deleteDialogMounted && (
                    <AlertDialog
                        confirmLabel="Delete connection"
                        description={
                            health.inUse
                                ? 'Workflows that use it stop working until they get another connection. You can’t undo this.'
                                : 'No workflow uses it, so nothing breaks. You can’t undo this.'
                        }
                        isPending={deleteConnectionMutation.isPending}
                        onCancel={() => setShowDeleteDialog(false)}
                        onConfirm={handleDeleteConfirm}
                        open={showDeleteDialog}
                        title={`Delete ${connection.name}?`}
                    />
                )}

                {connectedUserOwned && connectedUserId !== undefined && (
                    <ConnectedUserConnectionDialogs
                        connectedUserId={connectedUserId}
                        connection={connection}
                        deletable={connectedUserDeletable}
                        onCredentialsDialogClose={() => setConnectedUserCredentialsDialogOpen(false)}
                        onDeleteDialogClose={() => setShowDeleteDialog(false)}
                        provisionedIntegrationInstance={provisionedIntegrationInstance}
                        showCredentialsDialog={connectedUserCredentialsDialogOpen}
                        showDeleteDialog={showDeleteDialog}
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
                        showSharedOption
                        startInCredentialsMode={editDialogMode === 'credentials'}
                        title={
                            editDialogMode === 'credentials'
                                ? `Reconnect ${connection.name}`
                                : `Edit ${connection.name}`
                        }
                        useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                        useUpdateConnectionCredentialsMutation={useUpdateConnectionCredentialsMutation}
                        useUpdateConnectionMutation={useUpdateConnectionMutation}
                    />
                )}
            </li>
        );
    }
);

ConnectionRow.displayName = 'ConnectionRow';

export default ConnectionRow;
