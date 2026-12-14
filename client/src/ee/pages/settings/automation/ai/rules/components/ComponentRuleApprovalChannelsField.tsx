import Button from '@/components/Button/Button';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import ComponentConfigDialog, {
    type ComponentConfigDialogValuesI,
} from '@/shared/components/component-config/ComponentConfigDialog';
import {type ComponentRuleApprovalChannelInput} from '@/shared/middleware/graphql';
import {useGetRootComponentClusterElementDefinitions} from '@/shared/queries/platform/clusterElementDefinitions.queries';
import {PlusIcon, SettingsIcon, Trash2Icon} from 'lucide-react';
import {useMemo, useState} from 'react';

const EXCLUDED_COMPONENT_NAMES = ['approvalTask', 'chat'];

const toChannelKey = (componentName: string, clusterElementName: string) => `${componentName}/${clusterElementName}`;

interface ComponentRuleApprovalChannelsFieldProps {
    approvalChannels: ComponentRuleApprovalChannelInput[];
    onChange: (approvalChannels: ComponentRuleApprovalChannelInput[]) => void;
    workspaceId?: number;
}

const ComponentRuleApprovalChannelsField = ({
    approvalChannels,
    onChange,
    workspaceId,
}: ComponentRuleApprovalChannelsFieldProps) => {
    const [editingIndex, setEditingIndex] = useState<number | null>(null);
    const [selectedChannelKey, setSelectedChannelKey] = useState<string>('');
    const [showAddDialog, setShowAddDialog] = useState<boolean>(false);

    const {data: clusterElementDefinitions} = useGetRootComponentClusterElementDefinitions({
        clusterElementType: 'approvalChannels',
        rootComponentName: 'aiAgent',
        rootComponentVersion: 1,
    });

    const channelDefinitions = useMemo(
        () =>
            (clusterElementDefinitions ?? []).filter(
                (clusterElementDefinition) => !EXCLUDED_COMPONENT_NAMES.includes(clusterElementDefinition.componentName)
            ),
        [clusterElementDefinitions]
    );

    const findChannelDefinition = (channelKey: string) =>
        channelDefinitions.find(
            (channelDefinition) => toChannelKey(channelDefinition.componentName, channelDefinition.name) === channelKey
        );

    const getChannelLabel = (approvalChannel: ComponentRuleApprovalChannelInput) =>
        findChannelDefinition(toChannelKey(approvalChannel.componentName, approvalChannel.clusterElementName))?.title ||
        approvalChannel.componentName;

    const selectedChannelDefinition = findChannelDefinition(selectedChannelKey);

    const editingApprovalChannel = editingIndex === null ? undefined : approvalChannels[editingIndex];

    const closeAddDialog = () => {
        setShowAddDialog(false);
        setSelectedChannelKey('');
    };

    const handleAddSubmit = ({connectionId, parameters}: ComponentConfigDialogValuesI) => {
        if (!selectedChannelDefinition) {
            return;
        }

        onChange([
            ...approvalChannels,
            {
                clusterElementName: selectedChannelDefinition.name,
                componentName: selectedChannelDefinition.componentName,
                componentVersion: selectedChannelDefinition.componentVersion,
                connectionId,
                parameters,
            },
        ]);

        closeAddDialog();
    };

    const handleEditSubmit = ({connectionId, parameters}: ComponentConfigDialogValuesI) => {
        onChange(
            approvalChannels.map((approvalChannel, index) =>
                index === editingIndex ? {...approvalChannel, connectionId, parameters} : approvalChannel
            )
        );

        setEditingIndex(null);
    };

    return (
        <fieldset className="flex flex-col gap-2 border-0">
            <div className="flex items-center justify-between">
                <Label>Approval channels</Label>

                <Button
                    disabled={workspaceId == null}
                    icon={<PlusIcon />}
                    label="Add channel"
                    onClick={() => setShowAddDialog(true)}
                    size="sm"
                    type="button"
                    variant="outline"
                />
            </div>

            {approvalChannels.length > 0 && (
                <ul className="divide-y rounded-md border">
                    {approvalChannels.map((approvalChannel, index) => {
                        const channelLabel = getChannelLabel(approvalChannel);

                        const channelIcon = findChannelDefinition(
                            toChannelKey(approvalChannel.componentName, approvalChannel.clusterElementName)
                        )?.icon;

                        return (
                            <li
                                aria-label={channelLabel}
                                className="flex items-center justify-between gap-2 px-3 py-2"
                                key={`${approvalChannel.componentName}-${index}`}
                            >
                                <div className="flex min-w-0 items-center gap-2 text-sm">
                                    {channelIcon && <LazyLoadSVG className="size-5 flex-none" src={channelIcon} />}

                                    <span className="truncate">{channelLabel}</span>
                                </div>

                                <div className="flex flex-none items-center gap-1">
                                    <Button
                                        aria-label={`Edit ${channelLabel} channel`}
                                        disabled={workspaceId == null}
                                        icon={<SettingsIcon />}
                                        onClick={() => setEditingIndex(index)}
                                        size="iconSm"
                                        type="button"
                                        variant="ghost"
                                    />

                                    <Button
                                        aria-label={`Remove ${channelLabel} channel`}
                                        icon={<Trash2Icon />}
                                        onClick={() =>
                                            onChange(
                                                approvalChannels.filter((_, channelIndex) => channelIndex !== index)
                                            )
                                        }
                                        size="iconSm"
                                        type="button"
                                        variant="destructiveGhost"
                                    />
                                </div>
                            </li>
                        );
                    })}
                </ul>
            )}

            <p className="text-xs text-muted-foreground">
                Every request is listed under Approval Tasks, where an admin decides it. Add channels to announce it
                elsewhere too. In Slack, Telegram, Discord and WhatsApp, anyone who can press the buttons of the message
                can approve, admin or not, so pick a channel only your approvers can see. The person who started the run
                cannot approve it when signed in to ByteChef, but a channel does not recognize them.
            </p>

            {showAddDialog && workspaceId != null && (
                <ComponentConfigDialog
                    description="Choose a channel, then set the connection and properties it uses."
                    onClose={closeAddDialog}
                    onSubmit={handleAddSubmit}
                    open
                    picker={
                        <div className="space-y-1">
                            <Label htmlFor="component-rule-approval-channel">Channel</Label>

                            <Select onValueChange={setSelectedChannelKey} value={selectedChannelKey}>
                                <SelectTrigger aria-label="Channel" id="component-rule-approval-channel">
                                    <SelectValue placeholder="Choose a channel…" />
                                </SelectTrigger>

                                <SelectContent>
                                    {channelDefinitions.map((channelDefinition) => {
                                        const channelKey = toChannelKey(
                                            channelDefinition.componentName,
                                            channelDefinition.name
                                        );

                                        return (
                                            <SelectItem key={channelKey} value={channelKey}>
                                                {channelDefinition.title || channelDefinition.componentName}
                                            </SelectItem>
                                        );
                                    })}
                                </SelectContent>
                            </Select>
                        </div>
                    }
                    submitLabel="Add"
                    target={
                        selectedChannelDefinition
                            ? {
                                  clusterElementName: selectedChannelDefinition.name,
                                  componentName: selectedChannelDefinition.componentName,
                                  componentVersion: selectedChannelDefinition.componentVersion,
                                  kind: 'CLUSTER_ELEMENT',
                                  title: selectedChannelDefinition.title,
                              }
                            : null
                    }
                    title="Add Approval Channel"
                    workspaceId={workspaceId}
                />
            )}

            {editingApprovalChannel && workspaceId != null && (
                <ComponentConfigDialog
                    initialValues={{
                        connectionId: editingApprovalChannel.connectionId ?? null,
                        parameters: (editingApprovalChannel.parameters ?? {}) as Record<string, unknown>,
                    }}
                    onClose={() => setEditingIndex(null)}
                    onSubmit={handleEditSubmit}
                    open
                    target={{
                        clusterElementName: editingApprovalChannel.clusterElementName,
                        componentName: editingApprovalChannel.componentName,
                        componentVersion: editingApprovalChannel.componentVersion,
                        kind: 'CLUSTER_ELEMENT',
                        title: getChannelLabel(editingApprovalChannel),
                    }}
                    title={`Configure ${getChannelLabel(editingApprovalChannel)}`}
                    workspaceId={workspaceId}
                />
            )}
        </fieldset>
    );
};

export default ComponentRuleApprovalChannelsField;
