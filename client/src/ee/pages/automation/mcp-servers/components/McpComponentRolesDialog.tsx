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
import {MultiSelect} from '@/components/MultiSelect/MultiSelect';
import {McpComponent, McpServer} from '@/shared/middleware/graphql';

import useMcpComponentRolesDialog from './hooks/useMcpComponentRolesDialog';

interface McpComponentRolesDialogProps {
    mcpComponent: McpComponent;
    mcpServer: McpServer;
    onOpenChange: (open: boolean) => void;
}

const McpComponentRolesDialog = ({mcpComponent, mcpServer, onOpenChange}: McpComponentRolesDialogProps) => {
    const {
        canManageMembers,
        handleSave,
        isError,
        isLoading,
        isSaveDisabled,
        options,
        roleLabels,
        selectedValues,
        setSelectedValues,
    } = useMcpComponentRolesDialog({mcpComponent, mcpServer, onOpenChange});

    const loaded = !isLoading && !isError;
    const empty = canManageMembers ? selectedValues.length === 0 : roleLabels.length === 0;

    return (
        <Dialog onOpenChange={onOpenChange} open>
            <DialogContent>
                <DialogMain>
                    <DialogHeader
                        description={`Members with one of these roles can use the tools of ${mcpComponent.title || mcpComponent.componentName}.`}
                        title="Who can use these tools"
                    />

                    <DialogBody>
                        {canManageMembers && !isError && (
                            <fieldset className="space-y-2 border-0 p-0">
                                <label className="text-sm font-medium" htmlFor="mcp-component-required-roles">
                                    Roles
                                </label>

                                <MultiSelect
                                    id="mcp-component-required-roles"
                                    onValueChange={setSelectedValues}
                                    options={options}
                                    optionsLoading={isLoading}
                                    placeholder="Select roles"
                                    searchable
                                    value={selectedValues}
                                />
                            </fieldset>
                        )}

                        {!canManageMembers && loaded && !empty && (
                            <ul className="space-y-1 text-sm">
                                {roleLabels.map((roleLabel) => (
                                    <li key={roleLabel}>{roleLabel}</li>
                                ))}
                            </ul>
                        )}

                        {loaded && empty && (
                            <p className="text-sm text-content-neutral-secondary">
                                Only organization admins can use these tools
                            </p>
                        )}

                        {isError && (
                            <p className="text-sm text-content-destructive-primary">The roles could not be loaded.</p>
                        )}

                        {!mcpServer.enforceToolAuthorization && (
                            <p className="text-sm text-content-neutral-secondary">
                                The roles apply once Limit tools by role is turned on for this server.
                            </p>
                        )}
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        {canManageMembers && <Button disabled={isSaveDisabled} label="Save" onClick={handleSave} />}
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default McpComponentRolesDialog;
