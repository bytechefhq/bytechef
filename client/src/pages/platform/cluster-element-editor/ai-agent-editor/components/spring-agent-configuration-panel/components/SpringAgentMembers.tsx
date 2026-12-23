import Button from '@/components/Button/Button';
import WorkflowNodesPopoverMenu from '@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu';
import {PlusIcon} from 'lucide-react';

import SpringAgentMember from './SpringAgentMember';
import useSpringAgentMembers from './hooks/useSpringAgentMembers';

export default function SpringAgentMembers() {
    const {configuredConnectionKeys, members, rootWorkflowNodeName} = useSpringAgentMembers();

    return (
        <div className="space-y-2">
            <div className="mb-3 flex items-center justify-between">
                <h2>Agents, one after the other:</h2>

                {rootWorkflowNodeName && (
                    <WorkflowNodesPopoverMenu
                        clusterElementType="agents"
                        hideActionComponents
                        hideTaskDispatchers
                        hideTriggerComponents
                        multipleClusterElementsNode
                        sourceNodeId={rootWorkflowNodeName}
                    >
                        <Button icon={<PlusIcon />} label="Add Agent" size="sm" variant="outline" />
                    </WorkflowNodesPopoverMenu>
                )}
            </div>

            {members.length === 0 && (
                <p className="text-xs text-muted-foreground">
                    No agents added yet. Click &quot;Add Agent&quot; to add an agent or a group of agents.
                </p>
            )}

            {members.map((member) => (
                <SpringAgentMember
                    configuredConnectionKeys={configuredConnectionKeys}
                    key={member.item.name}
                    member={member}
                />
            ))}
        </div>
    );
}
