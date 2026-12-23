import Button from '@/components/Button/Button';
import AiAgentTool from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentTool';
import AiAgentToolDropdownMenu from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentToolDropdownMenu';
import AiAgentToolList from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentToolList';
import WorkflowNodesPopoverMenu from '@/pages/platform/workflow-editor/components/WorkflowNodesPopoverMenu';
import {
    BotIcon,
    GitForkIcon,
    ListOrderedIcon,
    type LucideIcon,
    PlusIcon,
    RepeatIcon,
    ShieldIcon,
    SplitIcon,
    WaypointsIcon,
} from 'lucide-react';

import {MemberI} from './hooks/useSpringAgentMembers';

interface SpringAgentMemberProps {
    configuredConnectionKeys: Set<string>;
    member: MemberI;
}

interface AddElementButtonProps {
    clusterElementType: string;
    label: string;
    memberName: string;
    multiple?: boolean;
}

interface MemberKindI {
    description: string;
    icon: LucideIcon;
}

const AGENT = 'agent';
const GUARDRAIL = 'guardrail';

const MEMBER_KINDS: Record<string, MemberKindI> = {
    agent: {description: 'agent', icon: BotIcon},
    conditional: {description: 'conditional: runs one of its agents', icon: SplitIcon},
    graph: {description: 'graph: follows its transitions', icon: WaypointsIcon},
    guardrail: {description: 'guardrail: checks the text', icon: ShieldIcon},
    loop: {description: 'loop: repeats until its condition is true', icon: RepeatIcon},
    parallel: {description: 'parallel: all at the same time', icon: GitForkIcon},
    sequence: {description: 'sequence: one after the other', icon: ListOrderedIcon},
};

function AddElementButton({clusterElementType, label, memberName, multiple = true}: AddElementButtonProps) {
    return (
        <WorkflowNodesPopoverMenu
            clusterElementType={clusterElementType}
            hideActionComponents
            hideTaskDispatchers
            hideTriggerComponents
            multipleClusterElementsNode={multiple}
            sourceNodeId={memberName}
        >
            <Button icon={<PlusIcon />} label={label} size="sm" variant="ghost" />
        </WorkflowNodesPopoverMenu>
    );
}

export default function SpringAgentMember({configuredConnectionKeys, member}: SpringAgentMemberProps) {
    const {guardrails, item, members, model, toolGroups, tools} = member;

    const {description, icon: KindIcon} = MEMBER_KINDS[item.operationName] || MEMBER_KINDS[AGENT];

    const isAgent = item.operationName === AGENT;
    const isGuardrail = item.operationName === GUARDRAIL;

    return (
        <fieldset aria-label={item.label} className="space-y-2 rounded border border-stroke-neutral-secondary p-2">
            <div className="flex items-center justify-between">
                <div className="flex min-w-0 items-center gap-1.5">
                    <KindIcon className="size-4 flex-none text-content-neutral-subtle" />

                    <span className="truncate text-xs font-medium">{item.label}</span>

                    <span className="truncate text-xs text-muted-foreground">{description}</span>
                </div>

                <div className="flex flex-none items-center">
                    {isAgent && !model && (
                        <AddElementButton
                            clusterElementType="model"
                            label="Own Model"
                            memberName={item.name}
                            multiple={false}
                        />
                    )}

                    {isAgent && <AddElementButton clusterElementType="tools" label="Tool" memberName={item.name} />}

                    {isGuardrail && (
                        <AddElementButton clusterElementType="guardrails" label="Guardrail" memberName={item.name} />
                    )}

                    {!isAgent && !isGuardrail && (
                        <AddElementButton clusterElementType="agents" label="Agent" memberName={item.name} />
                    )}

                    <AiAgentToolDropdownMenu tool={item} />
                </div>
            </div>

            {model && <AiAgentTool configuredConnectionKeys={configuredConnectionKeys} tool={model} />}

            {guardrails.map((guardrail) => (
                <AiAgentTool
                    configuredConnectionKeys={configuredConnectionKeys}
                    key={guardrail.name}
                    tool={guardrail}
                />
            ))}

            <AiAgentToolList
                configuredConnectionKeys={configuredConnectionKeys}
                toolGroups={toolGroups}
                tools={tools}
            />

            {!isAgent && !isGuardrail && members.length === 0 && (
                <p className="text-xs text-muted-foreground">No agents in this group yet.</p>
            )}

            {members.map((childMember) => (
                <SpringAgentMember
                    configuredConnectionKeys={configuredConnectionKeys}
                    key={childMember.item.name}
                    member={childMember}
                />
            ))}
        </fieldset>
    );
}
