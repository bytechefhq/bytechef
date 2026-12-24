import Button from '@/components/Button/Button';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ComponentConfigDialog, {
    type ComponentConfigDialogValuesI,
} from '@/shared/components/component-config/ComponentConfigDialog';
import {useGetRootComponentClusterElementDefinitions} from '@/shared/queries/platform/clusterElementDefinitions.queries';
import {SettingsIcon, Trash2Icon} from 'lucide-react';
import {useMemo, useState} from 'react';

const EXCLUDED_COMPONENT_NAMES = ['chat'];

export interface QuestionChannelI {
    clusterElementName: string;
    componentName: string;
    componentVersion: number;
    connectionId: string | null;
    parameters: Record<string, unknown>;
}

const toChannelKey = (componentName: string, clusterElementName: string) => `${componentName}/${clusterElementName}`;

const useQuestionChannelDefinitions = () => {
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

    return channelDefinitions;
};

interface AddQuestionChannelDialogPropsI {
    onClose: () => void;
    onSubmit: (questionChannel: QuestionChannelI) => void;
    workspaceId: number;
}

const AddQuestionChannelDialog = ({onClose, onSubmit, workspaceId}: AddQuestionChannelDialogPropsI) => {
    const [selectedChannelKey, setSelectedChannelKey] = useState<string>('');

    const channelDefinitions = useQuestionChannelDefinitions();

    const selectedChannelDefinition = channelDefinitions.find(
        (channelDefinition) =>
            toChannelKey(channelDefinition.componentName, channelDefinition.name) === selectedChannelKey
    );

    const handleSubmit = ({connectionId, parameters}: ComponentConfigDialogValuesI) => {
        if (!selectedChannelDefinition) {
            return;
        }

        onSubmit({
            clusterElementName: selectedChannelDefinition.name,
            componentName: selectedChannelDefinition.componentName,
            componentVersion: selectedChannelDefinition.componentVersion,
            connectionId,
            parameters,
        });
    };

    return (
        <ComponentConfigDialog
            description="Choose a channel, then set the connection and properties it uses."
            onClose={onClose}
            onSubmit={handleSubmit}
            open
            picker={
                <div className="space-y-1">
                    <Label htmlFor="agent-schedule-question-channel">Channel</Label>

                    <Select onValueChange={setSelectedChannelKey} value={selectedChannelKey}>
                        <SelectTrigger aria-label="Channel" id="agent-schedule-question-channel">
                            <SelectValue placeholder="Choose a channel…" />
                        </SelectTrigger>

                        <SelectContent>
                            {channelDefinitions.map((channelDefinition) => (
                                <SelectItem
                                    key={toChannelKey(channelDefinition.componentName, channelDefinition.name)}
                                    value={toChannelKey(channelDefinition.componentName, channelDefinition.name)}
                                >
                                    {channelDefinition.title || channelDefinition.componentName}
                                </SelectItem>
                            ))}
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
            title="Choose a Channel"
            workspaceId={workspaceId}
        />
    );
};

interface ChosenQuestionChannelPropsI {
    onChange: (questionChannel: QuestionChannelI | null) => void;
    questionChannel: QuestionChannelI;
    workspaceId: number | null;
}

const ChosenQuestionChannel = ({onChange, questionChannel, workspaceId}: ChosenQuestionChannelPropsI) => {
    const [showEditDialog, setShowEditDialog] = useState(false);

    const channelDefinitions = useQuestionChannelDefinitions();

    const channelDefinition = channelDefinitions.find(
        (definition) =>
            toChannelKey(definition.componentName, definition.name) ===
            toChannelKey(questionChannel.componentName, questionChannel.clusterElementName)
    );

    const channelLabel = channelDefinition?.title || questionChannel.componentName;

    const handleEditSubmit = ({connectionId, parameters}: ComponentConfigDialogValuesI) => {
        onChange({...questionChannel, connectionId, parameters});

        setShowEditDialog(false);
    };

    return (
        <>
            <div className="flex items-center justify-between gap-2 rounded-md border px-3 py-2">
                <div className="flex min-w-0 items-center gap-2 text-sm">
                    {channelDefinition?.icon && (
                        <LazyLoadSVG className="size-5 flex-none" src={channelDefinition.icon} />
                    )}

                    <span className="truncate">{channelLabel}</span>
                </div>

                <div className="flex flex-none items-center gap-1">
                    <Button
                        aria-label={`Edit ${channelLabel} channel`}
                        icon={<SettingsIcon />}
                        onClick={() => setShowEditDialog(true)}
                        size="iconSm"
                        type="button"
                        variant="ghost"
                    />

                    <Button
                        aria-label={`Remove ${channelLabel} channel`}
                        icon={<Trash2Icon />}
                        onClick={() => onChange(null)}
                        size="iconSm"
                        type="button"
                        variant="destructiveGhost"
                    />
                </div>
            </div>

            <p className="text-xs text-muted-foreground">
                If the agent needs an answer, it asks here and the run waits up to 24 hours.
            </p>

            {showEditDialog && workspaceId != null && (
                <ComponentConfigDialog
                    initialValues={{
                        connectionId: questionChannel.connectionId,
                        parameters: questionChannel.parameters,
                    }}
                    onClose={() => setShowEditDialog(false)}
                    onSubmit={handleEditSubmit}
                    open
                    target={{
                        clusterElementName: questionChannel.clusterElementName,
                        componentName: questionChannel.componentName,
                        componentVersion: questionChannel.componentVersion,
                        kind: 'CLUSTER_ELEMENT',
                        title: channelLabel,
                    }}
                    title={`Configure ${channelLabel}`}
                    workspaceId={workspaceId}
                />
            )}
        </>
    );
};

interface AgentScheduleQuestionChannelFieldPropsI {
    onChange: (questionChannel: QuestionChannelI | null) => void;
    questionChannel: QuestionChannelI | null;
}

const AgentScheduleQuestionChannelField = ({onChange, questionChannel}: AgentScheduleQuestionChannelFieldPropsI) => {
    const [showAddDialog, setShowAddDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const handleAddSubmit = (nextQuestionChannel: QuestionChannelI) => {
        onChange(nextQuestionChannel);

        setShowAddDialog(false);
    };

    return (
        <fieldset className="flex flex-col gap-2 border-0 p-0">
            <Label>Ask questions in</Label>

            {questionChannel ? (
                <ChosenQuestionChannel
                    onChange={onChange}
                    questionChannel={questionChannel}
                    workspaceId={currentWorkspaceId == null ? null : Number(currentWorkspaceId)}
                />
            ) : (
                <>
                    <div>
                        <Button
                            label="Choose a channel"
                            onClick={() => setShowAddDialog(true)}
                            size="sm"
                            type="button"
                            variant="outline"
                        />
                    </div>

                    <p className="text-xs text-muted-foreground">The agent does not ask questions in scheduled runs.</p>
                </>
            )}

            {showAddDialog && currentWorkspaceId != null && (
                <AddQuestionChannelDialog
                    onClose={() => setShowAddDialog(false)}
                    onSubmit={handleAddSubmit}
                    workspaceId={Number(currentWorkspaceId)}
                />
            )}
        </fieldset>
    );
};

export default AgentScheduleQuestionChannelField;
