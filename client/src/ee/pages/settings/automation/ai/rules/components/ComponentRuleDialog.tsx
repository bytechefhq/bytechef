import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Button} from '@/components/ui/button';
import {Checkbox} from '@/components/ui/checkbox';
import {Input} from '@/components/ui/input';
import {Label} from '@/components/ui/label';
import {RadioGroup, RadioGroupItem} from '@/components/ui/radio-group';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select';
import {Textarea} from '@/components/ui/textarea';
import ComponentRuleApprovalChannelsField from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleApprovalChannelsField';
import ComponentRuleFieldLabel from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleFieldLabel';
import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import RiskLevelBadge from '@/ee/pages/settings/automation/ai/rules/components/RiskLevelBadge';
import useComponentRuleCopilot from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleCopilot';
import {
    AGENT_RULES_COPILOT_LEVELS,
    getAgentRulesLevel,
} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {
    ComponentRuleActionType,
    type ComponentRuleApprovalChannelInput,
    ComponentRulePhase,
    type RiskLevel,
    useSaveComponentRuleMutation,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {SparklesIcon} from 'lucide-react';
import {useEffect, useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

const ALL_TOOLS_VALUE = '__all_tools__';
const CONDITION_EXAMPLE = "contains(inputParameters['channel'], 'sales')";

const normalizeCondition = (condition: string) => {
    let normalizedCondition = '';
    let openQuote: string | null = null;
    let pendingWhitespace = false;

    for (const character of condition.trim()) {
        if (openQuote === null && /\s/.test(character)) {
            pendingWhitespace = true;

            continue;
        }

        if (pendingWhitespace) {
            normalizedCondition += ' ';

            pendingWhitespace = false;
        }

        if (openQuote === null && (character === "'" || character === '"')) {
            openQuote = character;
        } else if (character === openQuote) {
            openQuote = null;
        }

        normalizedCondition += character;
    }

    return normalizedCondition;
};

interface ComponentRuleDialogProps {
    componentRule?: ComponentRuleItemType;
    onOpenChange: (open: boolean) => void;
    open: boolean;
    workspaceId: string | null;
}

const ComponentRuleDialog = ({componentRule, onOpenChange, open, workspaceId}: ComponentRuleDialogProps) => {
    const [approvalChannels, setApprovalChannels] = useState<ComponentRuleApprovalChannelInput[]>([]);
    const [componentName, setComponentName] = useState<string>('');
    const [condition, setCondition] = useState<string>('');
    const [description, setDescription] = useState<string>('');
    const [phase, setPhase] = useState<ComponentRulePhase>(ComponentRulePhase.Before);
    const [ruleAction, setRuleAction] = useState<ComponentRuleActionType>(ComponentRuleActionType.Block);
    const [strict, setStrict] = useState<boolean>(false);
    const [toolName, setToolName] = useState<string>(ALL_TOOLS_VALUE);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const connectionWorkspaceId = workspaceId === null ? currentWorkspaceId : Number(workspaceId);

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({});

    const selectedComponentDefinition = useMemo(
        () =>
            (componentDefinitions ?? []).find(
                (componentDefinitionBasic) => componentDefinitionBasic.name === componentName
            ),
        [componentDefinitions, componentName]
    );

    const {data: componentDefinition} = useGetComponentDefinitionQuery(
        {componentName, componentVersion: selectedComponentDefinition?.version ?? 1},
        !!componentName
    );

    const tools = useMemo(
        () =>
            (componentDefinition?.clusterElements ?? [])
                .filter((clusterElement) => clusterElement.type === 'TOOLS')
                .map((clusterElement) => ({
                    name: clusterElement.name,
                    riskLevel: clusterElement.riskLevel as RiskLevel | undefined,
                })),
        [componentDefinition?.clusterElements]
    );

    const saveComponentRuleMutation = useSaveComponentRuleMutation();

    const {copilotEnabled, copilotPanelOpen, handleCopilotClose, openCopilot} = useComponentRuleCopilot({
        componentName,
        currentCondition: condition,
        onConditionGenerated: setCondition,
        ruleLevel: AGENT_RULES_COPILOT_LEVELS[getAgentRulesLevel(workspaceId)],
        toolName: toolName === ALL_TOOLS_VALUE ? undefined : toolName,
        workspaceId: connectionWorkspaceId,
    });

    const saveDisabled = !componentName || !condition.trim() || saveComponentRuleMutation.isPending;

    const handleComponentNameChange = (value: string) => {
        setComponentName(value);
        setToolName(ALL_TOOLS_VALUE);
    };

    const handleDialogOpenChange = (nextOpen: boolean) => {
        if (!nextOpen) {
            handleCopilotClose();
        }

        onOpenChange(nextOpen);
    };

    const handleSave = () => {
        if (saveComponentRuleMutation.isPending) {
            return;
        }

        const normalizedCondition = normalizeCondition(condition);

        saveComponentRuleMutation.mutate(
            {
                approvalChannels: ruleAction === ComponentRuleActionType.RequireApproval ? approvalChannels : [],
                componentName,
                condition: normalizedCondition,
                description: description || null,
                enabled: componentRule ? componentRule.enabled : true,
                id: componentRule?.id,
                phase,
                ruleAction,
                strict,
                toolName: toolName === ALL_TOOLS_VALUE ? null : toolName,
                workspaceId,
            },
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['ComponentRules']});

                    handleDialogOpenChange(false);
                },
            }
        );
    };

    useEffect(() => {
        if (!open) {
            return;
        }

        setApprovalChannels(componentRule?.approvalChannels ?? []);
        setComponentName(componentRule?.componentName ?? '');
        setCondition(componentRule?.condition ?? '');
        setDescription(componentRule?.description ?? '');
        setPhase(componentRule?.phase ?? ComponentRulePhase.Before);
        setRuleAction(componentRule?.ruleAction ?? ComponentRuleActionType.Block);
        setStrict(componentRule?.strict ?? false);
        setToolName(componentRule?.toolName ?? ALL_TOOLS_VALUE);
    }, [componentRule, open]);

    useEffect(() => {
        if (
            phase === ComponentRulePhase.After &&
            (ruleAction === ComponentRuleActionType.Block || ruleAction === ComponentRuleActionType.RequireApproval)
        ) {
            setRuleAction(ComponentRuleActionType.Tag);
        }
    }, [phase, ruleAction]);

    return (
        <Dialog onOpenChange={handleDialogOpenChange} open={open}>
            <DialogContent className={twMerge(copilotPanelOpen && 'gap-2 sm:w-[1098px]')} size="md">
                <DialogMain>
                    <DialogHeader
                        description={`Block, tag or require approval for an agent's tool call, based on its values. ${
                            workspaceId === null
                                ? 'Applies to every workspace in the organization.'
                                : 'Applies to agents in this workspace only.'
                        }`}
                        title={componentRule ? 'Edit Rule' : 'Add Rule'}
                    />

                    <DialogBody>
                        <fieldset className="flex flex-col gap-4 border-0">
                            <div className="flex flex-col gap-2">
                                <ComponentRuleFieldLabel
                                    explanation="The component whose tools this rule checks when an AI agent calls them."
                                    htmlFor="component-rule-component"
                                    label="Component"
                                    required
                                />

                                <Select onValueChange={handleComponentNameChange} value={componentName}>
                                    <SelectTrigger aria-label="Component" aria-required id="component-rule-component">
                                        <SelectValue placeholder="Select a component" />
                                    </SelectTrigger>

                                    <SelectContent>
                                        {(componentDefinitions ?? []).map((componentDefinitionBasic) => (
                                            <SelectItem
                                                key={componentDefinitionBasic.name}
                                                value={componentDefinitionBasic.name}
                                            >
                                                {componentDefinitionBasic.title ?? componentDefinitionBasic.name}
                                            </SelectItem>
                                        ))}
                                    </SelectContent>
                                </Select>
                            </div>

                            <div className="flex flex-col gap-2">
                                <ComponentRuleFieldLabel
                                    explanation="Choose one tool, or keep All tools to check every tool of the component. The badge shows how much damage one call can do: Low, Medium, High or Critical. It is a hint and does not change what the rule does."
                                    htmlFor="component-rule-tool"
                                    label="Tool"
                                />

                                <Select disabled={!componentName} onValueChange={setToolName} value={toolName}>
                                    <SelectTrigger aria-label="Tool" id="component-rule-tool">
                                        <SelectValue />
                                    </SelectTrigger>

                                    <SelectContent>
                                        <SelectItem value={ALL_TOOLS_VALUE}>All tools</SelectItem>

                                        {tools.map((tool) => (
                                            <SelectItem key={tool.name} value={tool.name}>
                                                <span className="flex items-center gap-2">
                                                    {tool.name}

                                                    {tool.riskLevel && <RiskLevelBadge riskLevel={tool.riskLevel} />}
                                                </span>
                                            </SelectItem>
                                        ))}
                                    </SelectContent>
                                </Select>
                            </div>

                            <div className="flex flex-col gap-2">
                                <ComponentRuleFieldLabel
                                    explanation="Before checks the call before the tool runs, so the rule can still stop it. After checks the call and its result once the tool has run, so it can only tag."
                                    label="Phase"
                                />

                                <RadioGroup
                                    className="flex gap-4"
                                    onValueChange={(value) => setPhase(value as ComponentRulePhase)}
                                    value={phase}
                                >
                                    <div className="flex items-center gap-2">
                                        <RadioGroupItem
                                            aria-label="Before"
                                            id="component-rule-phase-before"
                                            value={ComponentRulePhase.Before}
                                        />

                                        <Label htmlFor="component-rule-phase-before">Before</Label>
                                    </div>

                                    <div className="flex items-center gap-2">
                                        <RadioGroupItem
                                            aria-label="After"
                                            id="component-rule-phase-after"
                                            value={ComponentRulePhase.After}
                                        />

                                        <Label htmlFor="component-rule-phase-after">After</Label>
                                    </div>
                                </RadioGroup>
                            </div>

                            <div className="flex flex-col gap-2">
                                <ComponentRuleFieldLabel
                                    explanation="Block refuses the call. Tag lets the call run and records it in the audit log. Require approval pauses the agent until someone approves or rejects the call."
                                    label="Enforcement"
                                />

                                <RadioGroup
                                    className="flex gap-4"
                                    onValueChange={(value) => setRuleAction(value as ComponentRuleActionType)}
                                    value={ruleAction}
                                >
                                    <div className="flex items-center gap-2">
                                        <RadioGroupItem
                                            aria-label="Block"
                                            disabled={phase === ComponentRulePhase.After}
                                            id="component-rule-action-block"
                                            value={ComponentRuleActionType.Block}
                                        />

                                        <Label htmlFor="component-rule-action-block">Block</Label>
                                    </div>

                                    <div className="flex items-center gap-2">
                                        <RadioGroupItem
                                            aria-label="Tag"
                                            id="component-rule-action-tag"
                                            value={ComponentRuleActionType.Tag}
                                        />

                                        <Label htmlFor="component-rule-action-tag">Tag</Label>
                                    </div>

                                    <div className="flex items-center gap-2">
                                        <RadioGroupItem
                                            aria-label="Require approval"
                                            disabled={phase === ComponentRulePhase.After}
                                            id="component-rule-action-require-approval"
                                            value={ComponentRuleActionType.RequireApproval}
                                        />

                                        <Label htmlFor="component-rule-action-require-approval">Require approval</Label>
                                    </div>
                                </RadioGroup>
                            </div>

                            {phase === ComponentRulePhase.After && (
                                <p className="text-xs text-muted-foreground">
                                    An After rule can only tag — the tool has already run, so a block or an approval
                                    request would not undo its side effects.
                                </p>
                            )}

                            {ruleAction === ComponentRuleActionType.RequireApproval && (
                                <ComponentRuleApprovalChannelsField
                                    approvalChannels={approvalChannels}
                                    onChange={setApprovalChannels}
                                    workspaceId={connectionWorkspaceId}
                                />
                            )}

                            <div className="flex flex-col gap-2">
                                <ComponentRuleFieldLabel
                                    explanation="A condition cannot be evaluated when, for example, it uses a value the call does not have. Off by default, so a mis-authored rule does not block your agents."
                                    htmlFor="component-rule-strict"
                                    label="Fail closed"
                                />

                                <div className="flex items-center gap-2">
                                    <Checkbox
                                        checked={strict}
                                        id="component-rule-strict"
                                        onCheckedChange={(checked) => setStrict(checked === true)}
                                    />

                                    <Label className="font-normal" htmlFor="component-rule-strict">
                                        Fire this rule when its condition cannot be evaluated
                                    </Label>
                                </div>
                            </div>

                            <div className="flex flex-col gap-2">
                                <ComponentRuleFieldLabel
                                    explanation="What the rule is for. An approval request shows it as the reason. If it is empty, the request shows the condition."
                                    htmlFor="component-rule-description"
                                    label="Description"
                                />

                                <Input
                                    id="component-rule-description"
                                    onChange={(event) => setDescription(event.target.value)}
                                    placeholder="Block deleting a record that still has an owner"
                                    value={description}
                                />
                            </div>

                            <div className="flex flex-col gap-2">
                                <div className="flex items-center justify-between">
                                    <ComponentRuleFieldLabel
                                        explanation="A formula that is true or false. You can also use functions such as equalsIgnoreCase and size."
                                        htmlFor="component-rule-condition"
                                        label="Condition"
                                        required
                                    />

                                    {copilotEnabled && (
                                        <Button
                                            disabled={!componentName || copilotPanelOpen}
                                            onClick={openCopilot}
                                            size="sm"
                                            type="button"
                                            variant="ghost"
                                        >
                                            <SparklesIcon className="mr-1 size-4" />
                                            Generate with AI
                                        </Button>
                                    )}
                                </div>

                                <Textarea
                                    aria-required
                                    className="font-mono text-xs"
                                    id="component-rule-condition"
                                    onChange={(event) => setCondition(event.target.value)}
                                    placeholder="inputParameters['ownerId'] != null"
                                    rows={4}
                                    value={condition}
                                />

                                <p className="text-xs text-muted-foreground">
                                    {phase === ComponentRulePhase.After
                                        ? 'The rule applies when this condition is true. Use inputParameters for the values the agent sent to the tool, and output for the result the tool returned. For example:'
                                        : 'The rule applies when this condition is true. Use inputParameters for the values the agent sends to the tool. For example:'}
                                </p>

                                <code className="text-xs text-muted-foreground">{CONDITION_EXAMPLE}</code>
                            </div>
                        </fieldset>
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button disabled={saveDisabled} onClick={handleSave}>
                            Save
                        </Button>
                    </DialogFooter>
                </DialogMain>

                <CopilotPanel
                    className="rounded-lg border border-stroke-neutral-primary"
                    onClose={handleCopilotClose}
                    open={copilotPanelOpen}
                    source={Source.COMPONENT_RULE}
                />
            </DialogContent>
        </Dialog>
    );
};

export default ComponentRuleDialog;
