import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox/ComboBox';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import {Label} from '@/components/ui/label';
import {toVisibleSource} from '@/pages/automation/apps/byteChefAppSourceText';
import {formatAppDataTableOperations, formatAppServerSetValues} from '@/pages/automation/apps/constants';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {
    AppVersion,
    useAppDataTablesQuery,
    useAppWorkflowsQuery,
    useDataTablesQuery,
    useDeployAppInstanceMutation,
    usePublishByteChefAppMutation,
} from '@/shared/middleware/graphql';
import {useEffect, useMemo, useState} from 'react';

type AppDeployVersionType = Pick<AppVersion, 'createdDate' | 'gitCommitSha' | 'id' | 'name'>;

const NO_APP_VERSIONS: AppDeployVersionType[] = [];

export interface ByteChefAppPublicationI {
    acceptedSha256: string;
    acceptedSource: string;
    environmentId: string;
    workspaceId: string;
}

interface ByteChefAppPublishBodyProps {
    appInstanceId: string;
    byteChefAppPublication: ByteChefAppPublicationI;
    onVersionNameChange: (versionName: string) => void;
    versionName: string;
}

const ByteChefAppPublishBody = ({
    appInstanceId,
    byteChefAppPublication,
    onVersionNameChange,
    versionName,
}: ByteChefAppPublishBodyProps) => {
    const {data: appWorkflowsData} = useAppWorkflowsQuery({appInstanceId});

    const {data: appDataTablesData} = useAppDataTablesQuery({appInstanceId});

    const {data: dataTablesData} = useDataTablesQuery({
        environmentId: byteChefAppPublication.environmentId,
        workspaceId: byteChefAppPublication.workspaceId,
    });

    const dataTableNames = useMemo(
        () => new Map((dataTablesData?.dataTables ?? []).map((dataTable) => [dataTable.id, dataTable.baseName])),
        [dataTablesData?.dataTables]
    );

    const visibleSource = useMemo(
        () => toVisibleSource(byteChefAppPublication.acceptedSource),
        [byteChefAppPublication.acceptedSource]
    );

    const appWorkflows = appWorkflowsData?.appWorkflows ?? [];
    const appDataTables = appDataTablesData?.appDataTables ?? [];

    return (
        <div className="space-y-4">
            <fieldset className="space-y-2 border-0 p-0">
                <Label htmlFor="byte-chef-app-version-name">Version name</Label>

                <Input
                    id="byte-chef-app-version-name"
                    onChange={(event) => onVersionNameChange(event.target.value)}
                    placeholder="1.0.0"
                    value={versionName}
                />
            </fieldset>

            <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                <section aria-label="Accepted source" className="min-w-0 space-y-2">
                    <h3 className="text-sm font-semibold">Source</h3>

                    <p className="text-xs break-all text-content-neutral-secondary">
                        {`SHA-256 ${byteChefAppPublication.acceptedSha256}`}
                    </p>

                    <pre className="max-h-80 overflow-auto rounded-md border p-2 text-xs">{visibleSource.text}</pre>
                </section>

                <section aria-label="Bindings" className="min-w-0 space-y-2">
                    <h3 className="text-sm font-semibold">Bindings</h3>

                    <dl className="grid grid-cols-[max-content_1fr] gap-x-4 gap-y-2 text-sm">
                        {appWorkflows.map((appWorkflow) => (
                            <div className="contents" key={`workflow-${appWorkflow.workflowKey}`}>
                                <dt className="font-medium">{appWorkflow.workflowKey}</dt>

                                <dd>{appWorkflow.workflowName}</dd>
                            </div>
                        ))}

                        {appDataTables.map((appDataTable) => (
                            <div className="contents" key={`data-table-${appDataTable.key}`}>
                                <dt className="font-medium">{appDataTable.key}</dt>

                                <dd className="space-y-1">
                                    {dataTablesData && (
                                        <p>{dataTableNames.get(appDataTable.dataTableId) || 'Unavailable'}</p>
                                    )}

                                    <p className="text-xs text-content-neutral-secondary">
                                        {[
                                            formatAppDataTableOperations(appDataTable.operations),
                                            appDataTable.ownerColumn && `owner column ${appDataTable.ownerColumn}`,
                                            appDataTable.writableColumns.length > 0 &&
                                                `writes ${appDataTable.writableColumns.join(', ')}`,
                                            appDataTable.serverSetValues.length > 0 &&
                                                `sets ${formatAppServerSetValues(appDataTable.serverSetValues)}`,
                                        ]
                                            .filter(Boolean)
                                            .join('; ')}
                                    </p>
                                </dd>
                            </div>
                        ))}
                    </dl>

                    {appWorkflows.length === 0 && appDataTables.length === 0 && (
                        <p className="text-sm text-content-neutral-secondary">This instance has no bindings.</p>
                    )}
                </section>
            </div>
        </div>
    );
};

interface AppDeployDialogProps {
    appInstanceId: string;
    appVersions?: AppDeployVersionType[];
    byteChefAppPublication?: ByteChefAppPublicationI;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const AppDeployDialog = ({
    appInstanceId,
    appVersions = NO_APP_VERSIONS,
    byteChefAppPublication,
    onOpenChange,
    open,
}: AppDeployDialogProps) => {
    const [selectedAppVersionId, setSelectedAppVersionId] = useState<string>('');
    const [versionName, setVersionName] = useState('');

    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const deployAppInstanceMutation = useDeployAppInstanceMutation({
        onSuccess: () => {
            invalidateAppDeploymentQueries();

            onOpenChange(false);
        },
    });

    const publishByteChefAppMutation = usePublishByteChefAppMutation({
        onSuccess: () => {
            invalidateAppDeploymentQueries();

            onOpenChange(false);
        },
    });

    const versionItems = useMemo(
        () =>
            appVersions.map((appVersion) => ({
                label: appVersion.gitCommitSha
                    ? `${appVersion.name} (${appVersion.gitCommitSha.substring(0, 7)})`
                    : appVersion.name,
                value: appVersion.id,
            })),
        [appVersions]
    );

    const newestAppVersionId = appVersions[0]?.id || '';

    const trimmedVersionName = versionName.trim();

    useEffect(() => {
        if (open) {
            setSelectedAppVersionId(newestAppVersionId);
            setVersionName('');
        }
    }, [newestAppVersionId, open]);

    return (
        <Dialog onOpenChange={onOpenChange} open={open}>
            <DialogContent size={byteChefAppPublication ? 'lg' : 'md'}>
                <DialogMain>
                    {byteChefAppPublication ? (
                        <DialogHeader
                            description="Publishing stores the accepted source with the bindings below as a new version and makes it current on this instance."
                            title="Publish a version"
                        />
                    ) : (
                        <DialogHeader
                            description="The hosting provider builds and publishes the chosen version. The list shows the newest versions first."
                            title="Deploy a version"
                        />
                    )}

                    <DialogBody>
                        {byteChefAppPublication ? (
                            <ByteChefAppPublishBody
                                appInstanceId={appInstanceId}
                                byteChefAppPublication={byteChefAppPublication}
                                onVersionNameChange={setVersionName}
                                versionName={versionName}
                            />
                        ) : (
                            <fieldset className="space-y-2 border-0 p-0">
                                <Label>Version</Label>

                                <ComboBox
                                    aria-label="Version"
                                    emptyMessage="This app has no versions."
                                    items={versionItems}
                                    onChange={(item) => setSelectedAppVersionId(item?.value ?? '')}
                                    value={selectedAppVersionId}
                                />
                            </fieldset>
                        )}
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        {byteChefAppPublication ? (
                            <Button
                                disabled={!trimmedVersionName || publishByteChefAppMutation.isPending}
                                label="Publish"
                                onClick={() =>
                                    publishByteChefAppMutation.mutate({
                                        acceptedSha256: byteChefAppPublication.acceptedSha256,
                                        appInstanceId,
                                        versionName: trimmedVersionName,
                                    })
                                }
                            />
                        ) : (
                            <Button
                                disabled={!selectedAppVersionId || deployAppInstanceMutation.isPending}
                                label="Deploy"
                                onClick={() =>
                                    deployAppInstanceMutation.mutate({
                                        appInstanceId,
                                        appVersionId: selectedAppVersionId,
                                    })
                                }
                            />
                        )}
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AppDeployDialog;
