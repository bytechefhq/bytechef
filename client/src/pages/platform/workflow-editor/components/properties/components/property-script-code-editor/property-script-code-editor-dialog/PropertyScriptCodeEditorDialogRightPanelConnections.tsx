import Button from '@/components/Button/Button';
import {Card, CardContent, CardHeader, CardTitle} from '@/components/ui/card';
import PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery';
import PropertyScriptCodeEditorDialogRightPanelConnectionsLabel from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanelConnectionsLabel';
import PropertyScriptCodeEditorDialogRightPanelConnectionsPopover from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanelConnectionsPopover';
import PropertyScriptCodeEditorDialogRightPanelConnectionsSelect from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanelConnectionsSelect';
import {usePropertyScriptCodeEditorDialogRightPanelConnections} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/hooks/usePropertyScriptCodeEditorDialogRightPanelConnections';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import ConnectionDialog from '@/shared/components/connection/ConnectionDialog';
import {ComponentConnection, Workflow} from '@/shared/middleware/platform/configuration';
import {LinkIcon, XIcon} from 'lucide-react';

const PropertyScriptCodeEditorDialogRightPanelConnections = ({
    componentConnections,
    language,
    workflow,
    workflowNodeName,
}: {
    componentConnections: ComponentConnection[];
    language: string;
    workflow: Workflow;
    workflowNodeName: string;
}) => {
    const {
        ConnectionKeys,
        componentDefinitions,
        handleCloseConnectionNote,
        handleOnRemoveClick,
        handleOnSubmit,
        setShowNewConnectionDialog,
        showConnectionNote,
        showNewConnectionDialog,
        useCreateConnectionMutation,
        useGetConnectionTagsQuery,
        workflowTestConfigurationConnections,
    } = usePropertyScriptCodeEditorDialogRightPanelConnections({
        componentConnections,
        workflow,
        workflowNodeName,
    });

    const readOnly = useWorkflowEditorReadOnly();

    return (
        <Card className="min-h-full gap-0 border-none py-0 shadow-none">
            <CardContent className="flex flex-1 flex-col px-4">
                <CardHeader className="px-0 py-4">
                    <CardTitle>Connections</CardTitle>
                </CardHeader>

                <PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language={language} />

                {componentConnections?.length ? (
                    <>
                        {componentConnections.map((workflowConnection) => {
                            const workflowTestConfigurationConnection =
                                workflowTestConfigurationConnections &&
                                workflowTestConfigurationConnections.length > 0 &&
                                workflowTestConfigurationConnections
                                    ? workflowTestConfigurationConnections.filter(
                                          (workflowTestConfigurationConnection) =>
                                              workflowTestConfigurationConnection.workflowConnectionKey ===
                                              workflowConnection.key
                                      )[0]
                                    : undefined;

                            return (
                                <fieldset className="space-y-2" key={workflowConnection.key}>
                                    <PropertyScriptCodeEditorDialogRightPanelConnectionsLabel
                                        componentConnection={workflowConnection}
                                        onRemoveClick={() => handleOnRemoveClick(workflowConnection.key)}
                                    />

                                    <PropertyScriptCodeEditorDialogRightPanelConnectionsSelect
                                        componentConnection={workflowConnection}
                                        workflowId={workflow.id!}
                                        workflowNodeName={workflowNodeName}
                                        workflowTestConfigurationConnection={workflowTestConfigurationConnection}
                                    />
                                </fieldset>
                            );
                        })}

                        {!readOnly && (
                            <div className="mt-3 flex justify-end">
                                <PropertyScriptCodeEditorDialogRightPanelConnectionsPopover onSubmit={handleOnSubmit} />
                            </div>
                        )}
                    </>
                ) : (
                    <div className="flex flex-1 flex-col items-center justify-center pb-4">
                        <div className="w-full px-2 3xl:mx-auto 3xl:w-4/5">
                            <div className="text-center">
                                <span className="mx-auto inline-block">
                                    <LinkIcon className="size-6 text-content-neutral-tertiary" />
                                </span>

                                <h3 className="mt-2 text-sm font-semibold">No defined connections</h3>

                                <p className="mt-1 text-sm text-content-neutral-secondary">
                                    You have not defined any connection to use inside this script yet.
                                </p>

                                {!readOnly && (
                                    <div className="mt-6">
                                        <PropertyScriptCodeEditorDialogRightPanelConnectionsPopover
                                            onSubmit={handleOnSubmit}
                                            triggerNode={<Button label="Add Connection" />}
                                        />
                                    </div>
                                )}
                            </div>
                        </div>

                        {showConnectionNote && (
                            <div className="mt-4 flex flex-col rounded-md bg-surface-warning-secondary p-4 text-content-neutral-primary">
                                <div className="flex items-center pb-2">
                                    <span className="font-medium">Note</span>

                                    <Button
                                        className="ml-auto hover:bg-transparent active:bg-transparent active:text-content-neutral-primary"
                                        icon={<XIcon aria-hidden="true" />}
                                        onClick={handleCloseConnectionNote}
                                        size="iconXs"
                                        title="Close the note"
                                        variant="ghost"
                                    />
                                </div>

                                <p className="text-sm text-content-neutral-primary">
                                    The selected connections are used for testing purposes only.
                                </p>
                            </div>
                        )}
                    </div>
                )}

                {showNewConnectionDialog && componentDefinitions && (
                    <ConnectionDialog
                        componentDefinitions={componentDefinitions}
                        connectionTagsQueryKey={ConnectionKeys!.connectionTags}
                        connectionsQueryKey={ConnectionKeys!.connections}
                        onClose={() => setShowNewConnectionDialog(false)}
                        useCreateConnectionMutation={useCreateConnectionMutation}
                        useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                    />
                )}
            </CardContent>
        </Card>
    );
};

export default PropertyScriptCodeEditorDialogRightPanelConnections;
