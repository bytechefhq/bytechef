import Button from '@/components/Button/Button';
import WorkflowNodesPopoverMenu from '@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu';
import {PlusIcon, ShieldCheckIcon} from 'lucide-react';

import AiAgentTool from './AiAgentTool';
import AiAgentToolDropdownMenu from './AiAgentToolDropdownMenu';
import {ToolGroupI, ToolItemI} from './hooks/useAiAgentTools';

interface AiAgentToolListProps {
    configuredConnectionKeys: Set<string>;
    toolGroups: ToolGroupI[];
    tools: ToolItemI[];
}

export default function AiAgentToolList({configuredConnectionKeys, toolGroups, tools}: AiAgentToolListProps) {
    return (
        <>
            {tools.map((tool, toolIndex) => (
                <AiAgentTool
                    configuredConnectionKeys={configuredConnectionKeys}
                    key={`${tool.name}-${toolIndex}`}
                    tool={tool}
                />
            ))}

            {toolGroups.map((toolGroup) => (
                <fieldset
                    aria-label={`${toolGroup.label} requires approval`}
                    className="space-y-2 rounded border border-stroke-neutral-secondary p-2"
                    key={toolGroup.name}
                >
                    <div className="flex items-center justify-between">
                        <div className="flex items-center gap-1">
                            <ShieldCheckIcon className="size-3.5 text-amber-600" />

                            <span className="text-xs font-medium">{toolGroup.label}</span>

                            <span className="text-xs text-muted-foreground">requires approval</span>
                        </div>

                        <div className="flex items-center">
                            <WorkflowNodesPopoverMenu
                                clusterElementType="tools"
                                hideActionComponents
                                hideTaskDispatchers
                                hideTriggerComponents
                                multipleClusterElementsNode
                                sourceNodeId={toolGroup.name}
                            >
                                <Button icon={<PlusIcon />} label="Add Tool" size="sm" variant="ghost" />
                            </WorkflowNodesPopoverMenu>

                            <AiAgentToolDropdownMenu tool={toolGroup.tool} />
                        </div>
                    </div>

                    {toolGroup.tools.length === 0 && (
                        <p className="text-xs text-muted-foreground">No tools gated yet.</p>
                    )}

                    {toolGroup.tools.map((tool, toolIndex) => (
                        <AiAgentTool
                            configuredConnectionKeys={configuredConnectionKeys}
                            key={`${tool.name}-${toolIndex}`}
                            tool={tool}
                        />
                    ))}

                    <div className="flex items-center justify-between">
                        <span className="text-xs text-muted-foreground">
                            {toolGroup.channels.length ? 'Channels:' : 'Channels: chat (default)'}
                        </span>

                        <WorkflowNodesPopoverMenu
                            clusterElementType="approvalChannels"
                            hideActionComponents
                            hideTaskDispatchers
                            hideTriggerComponents
                            multipleClusterElementsNode
                            sourceNodeId={toolGroup.name}
                        >
                            <Button icon={<PlusIcon />} label="Add Channel" size="sm" variant="ghost" />
                        </WorkflowNodesPopoverMenu>
                    </div>

                    {toolGroup.channels.map((channel, channelIndex) => (
                        <AiAgentTool
                            configuredConnectionKeys={configuredConnectionKeys}
                            key={`${channel.name}-${channelIndex}`}
                            tool={channel}
                        />
                    ))}
                </fieldset>
            ))}
        </>
    );
}
