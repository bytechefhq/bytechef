import '@/shared/styles/dropdownMenu.css';
import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import AppBindingDialog from '@/pages/automation/apps/components/AppBindingDialog';
import AppDataTableBindingDialog from '@/pages/automation/apps/components/AppDataTableBindingDialog';
import {formatAppDataTableOperations, formatAppServerSetValues} from '@/pages/automation/apps/constants';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {
    AppBinding,
    useAppBindingsQuery,
    useAppDataTablesQuery,
    useDataTablesQuery,
    useUnbindAppConnectionMutation,
    useUnbindAppDataTableMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {DatabaseIcon, EditIcon, EllipsisVerticalIcon, LinkIcon, Trash2Icon} from 'lucide-react';
import {useMemo, useState} from 'react';

interface AppDataTableScopeI {
    environmentId: string;
    workspaceId: string;
}

interface AppConnectionBindingsProps {
    appInstanceId: string;
    canManage: boolean;
}

interface AppDataTableBindingsProps extends AppConnectionBindingsProps {
    dataTables: AppDataTableScopeI;
}

interface AppBindingsTabProps extends AppConnectionBindingsProps {
    dataTables?: AppDataTableScopeI;
}

const AppDataTableBindings = ({appInstanceId, canManage, dataTables}: AppDataTableBindingsProps) => {
    const [keyToUnbind, setKeyToUnbind] = useState<string | undefined>();

    const queryClient = useQueryClient();

    const {data, error, isLoading} = useAppDataTablesQuery({appInstanceId}, {enabled: canManage});

    const {data: dataTablesData} = useDataTablesQuery(
        {environmentId: dataTables.environmentId, workspaceId: dataTables.workspaceId},
        {enabled: canManage}
    );

    const unbindAppDataTableMutation = useUnbindAppDataTableMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['appDataTables']});

            setKeyToUnbind(undefined);
        },
    });

    const dataTableNames = useMemo(
        () => new Map((dataTablesData?.dataTables ?? []).map((dataTable) => [dataTable.id, dataTable.baseName])),
        [dataTablesData?.dataTables]
    );

    if (!canManage) {
        return (
            <p className="text-sm text-content-neutral-secondary">
                Only people who can manage this app can see the data tables it uses.
            </p>
        );
    }

    const appDataTables = data?.appDataTables ?? [];

    const bindingsEditable = Number(dataTables.environmentId) === DEVELOPMENT_ENVIRONMENT;

    const empty = !isLoading && !error && appDataTables.length === 0;

    const bindDataTableButton = bindingsEditable && (
        <AppDataTableBindingDialog
            appInstanceId={appInstanceId}
            environmentId={dataTables.environmentId}
            triggerNode={<Button label="Bind Data Table" />}
            workspaceId={dataTables.workspaceId}
        />
    );

    return (
        <div className="flex flex-1 flex-col space-y-4">
            {!empty && (
                <div className="flex flex-col items-start gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <p className="text-sm text-content-neutral-secondary">
                        {bindingsEditable
                            ? 'The data tables this app can call, with what each call may read and write.'
                            : 'The data tables this app can call. They change only by promoting a version from Development.'}
                    </p>

                    {bindDataTableButton}
                </div>
            )}

            <PageLoader errors={[error as Error | null]} loading={isLoading}>
                {appDataTables.length > 0 ? (
                    <Table>
                        <TableHeader>
                            <TableRow>
                                <TableHead>Table key</TableHead>

                                <TableHead>Data table</TableHead>

                                <TableHead>Operations</TableHead>

                                <TableHead className="max-sm:hidden">Owner column</TableHead>

                                <TableHead className="max-md:hidden">Writable columns</TableHead>

                                <TableHead className="max-md:hidden">Server-set values</TableHead>

                                <TableHead />
                            </TableRow>
                        </TableHeader>

                        <TableBody>
                            {appDataTables.map((appDataTable) => (
                                <TableRow key={appDataTable.key}>
                                    <TableCell className="font-medium">{appDataTable.key}</TableCell>

                                    <TableCell>
                                        {dataTablesData &&
                                            (dataTableNames.get(appDataTable.dataTableId) || (
                                                <span
                                                    className="text-content-warning-primary"
                                                    title="This data table is gone, so calls through this binding fail."
                                                >
                                                    Unavailable
                                                </span>
                                            ))}
                                    </TableCell>

                                    <TableCell>{formatAppDataTableOperations(appDataTable.operations)}</TableCell>

                                    <TableCell className="max-sm:hidden">{appDataTable.ownerColumn || '-'}</TableCell>

                                    <TableCell className="max-md:hidden">
                                        {appDataTable.writableColumns.join(', ') || '-'}
                                    </TableCell>

                                    <TableCell className="max-md:hidden">
                                        {formatAppServerSetValues(appDataTable.serverSetValues) || '-'}
                                    </TableCell>

                                    <TableCell className="text-right">
                                        {bindingsEditable && (
                                            <DropdownMenu>
                                                <DropdownMenuTrigger asChild>
                                                    <Button
                                                        aria-label={`${appDataTable.key} actions`}
                                                        icon={<EllipsisVerticalIcon />}
                                                        size="icon"
                                                        variant="ghost"
                                                    />
                                                </DropdownMenuTrigger>

                                                <DropdownMenuContent align="end" className="p-0">
                                                    <DropdownMenuItem
                                                        className="dropdown-menu-item-destructive"
                                                        onClick={() => setKeyToUnbind(appDataTable.key)}
                                                        variant="destructive"
                                                    >
                                                        <Trash2Icon /> Unbind
                                                    </DropdownMenuItem>
                                                </DropdownMenuContent>
                                            </DropdownMenu>
                                        )}
                                    </TableCell>
                                </TableRow>
                            ))}
                        </TableBody>
                    </Table>
                ) : (
                    <EmptyState
                        actions={bindDataTableButton}
                        description={
                            bindingsEditable
                                ? 'Bind a data table so the app can read and write its rows. Each binding lists the operations and columns the app may use.'
                                : 'The data tables of this instance change only by promoting a version from Development.'
                        }
                        icon={<DatabaseIcon />}
                        title="No data tables bound"
                    />
                )}
            </PageLoader>

            <AlertDialog
                confirmLabel="Unbind"
                description={`Unbind "${keyToUnbind}"? The app can no longer use this data table.`}
                isPending={unbindAppDataTableMutation.isPending}
                onCancel={() => setKeyToUnbind(undefined)}
                onConfirm={() => {
                    if (keyToUnbind) {
                        unbindAppDataTableMutation.mutate({appInstanceId, key: keyToUnbind});
                    }
                }}
                open={keyToUnbind !== undefined}
                title="Unbind data table?"
            />
        </div>
    );
};

const AppConnectionBindings = ({appInstanceId, canManage}: AppConnectionBindingsProps) => {
    const [bindingKeyToUnbind, setBindingKeyToUnbind] = useState<string | undefined>();
    const [bindingToEdit, setBindingToEdit] = useState<AppBinding | undefined>();

    const queryClient = useQueryClient();

    const {data, error, isLoading} = useAppBindingsQuery({appInstanceId});

    const unbindAppConnectionMutation = useUnbindAppConnectionMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['appBindings']});

            setBindingKeyToUnbind(undefined);
        },
    });

    const appBindings = data?.appBindings ?? [];

    const empty = !isLoading && !error && appBindings.length === 0;

    const bindConnectionButton = canManage && (
        <AppBindingDialog appInstanceId={appInstanceId} triggerNode={<Button label="Bind Connection" />} />
    );

    return (
        <div className="flex flex-1 flex-col space-y-4">
            {!empty && (
                <div className="flex flex-col items-start gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <p className="text-sm text-content-neutral-secondary">
                        The connections this app can use. The app never sees the credentials.
                    </p>

                    {bindConnectionButton}
                </div>
            )}

            <PageLoader errors={[error as Error | null]} loading={isLoading}>
                {appBindings.length > 0 ? (
                    <Table>
                        <TableHeader>
                            <TableRow>
                                <TableHead>Binding key</TableHead>

                                <TableHead>Connection</TableHead>

                                <TableHead className="max-sm:hidden">Component</TableHead>

                                <TableHead className="max-md:hidden">Actions</TableHead>

                                <TableHead className="max-md:hidden">Tools</TableHead>

                                <TableHead className="max-md:hidden">Proxy methods</TableHead>

                                <TableHead />
                            </TableRow>
                        </TableHeader>

                        <TableBody>
                            {appBindings.map((appBinding) => (
                                <TableRow key={appBinding.id}>
                                    <TableCell className="font-medium">{appBinding.bindingKey}</TableCell>

                                    <TableCell>{appBinding.connectionName}</TableCell>

                                    <TableCell className="max-sm:hidden">
                                        {appBinding.componentName}

                                        {appBinding.componentVersion == null && (
                                            <span
                                                className="ml-2 text-content-warning-primary"
                                                title="This connection's component cannot be found, so calls through this binding fail."
                                            >
                                                Unavailable
                                            </span>
                                        )}
                                    </TableCell>

                                    <TableCell className="max-md:hidden">{appBinding.actionNames.length}</TableCell>

                                    <TableCell className="max-md:hidden">{appBinding.toolNames.length}</TableCell>

                                    <TableCell className="max-md:hidden">
                                        {appBinding.proxyEnabled
                                            ? appBinding.proxyAllowedMethods.join(', ') || '-'
                                            : 'Off'}
                                    </TableCell>

                                    <TableCell className="text-right">
                                        {canManage && (
                                            <DropdownMenu>
                                                <DropdownMenuTrigger asChild>
                                                    <Button
                                                        aria-label={`${appBinding.bindingKey} actions`}
                                                        icon={<EllipsisVerticalIcon />}
                                                        size="icon"
                                                        variant="ghost"
                                                    />
                                                </DropdownMenuTrigger>

                                                <DropdownMenuContent align="end" className="p-0">
                                                    <DropdownMenuItem
                                                        className="dropdown-menu-item"
                                                        onClick={() => setBindingToEdit(appBinding)}
                                                    >
                                                        <EditIcon /> Edit
                                                    </DropdownMenuItem>

                                                    <DropdownMenuSeparator className="m-0" />

                                                    <DropdownMenuItem
                                                        className="dropdown-menu-item-destructive"
                                                        onClick={() => setBindingKeyToUnbind(appBinding.bindingKey)}
                                                        variant="destructive"
                                                    >
                                                        <Trash2Icon /> Unbind
                                                    </DropdownMenuItem>
                                                </DropdownMenuContent>
                                            </DropdownMenu>
                                        )}
                                    </TableCell>
                                </TableRow>
                            ))}
                        </TableBody>
                    </Table>
                ) : (
                    <EmptyState
                        actions={bindConnectionButton}
                        description="Bind a connection so the app can run its actions and tools, or call its API through ByteChef. The app never sees the credentials."
                        icon={<LinkIcon />}
                        title="No connections bound"
                    />
                )}
            </PageLoader>

            {bindingToEdit && (
                <AppBindingDialog
                    appInstanceId={appInstanceId}
                    binding={{
                        actionNames: bindingToEdit.actionNames,
                        bindingKey: bindingToEdit.bindingKey,
                        connectionId: bindingToEdit.connectionId,
                        proxyAllowedMethods: bindingToEdit.proxyAllowedMethods,
                        proxyEnabled: bindingToEdit.proxyEnabled,
                        toolNames: bindingToEdit.toolNames,
                    }}
                    key={bindingToEdit.bindingKey}
                    onClose={() => setBindingToEdit(undefined)}
                />
            )}

            <AlertDialog
                confirmLabel="Unbind"
                description={`Unbind "${bindingKeyToUnbind}"? The app can no longer use this connection.`}
                isPending={unbindAppConnectionMutation.isPending}
                onCancel={() => setBindingKeyToUnbind(undefined)}
                onConfirm={() => {
                    if (bindingKeyToUnbind) {
                        unbindAppConnectionMutation.mutate({appInstanceId, bindingKey: bindingKeyToUnbind});
                    }
                }}
                open={bindingKeyToUnbind !== undefined}
                title="Unbind connection?"
            />
        </div>
    );
};

const AppBindingsTab = ({appInstanceId, canManage, dataTables}: AppBindingsTabProps) =>
    dataTables ? (
        <AppDataTableBindings appInstanceId={appInstanceId} canManage={canManage} dataTables={dataTables} />
    ) : (
        <AppConnectionBindings appInstanceId={appInstanceId} canManage={canManage} />
    );

export default AppBindingsTab;
