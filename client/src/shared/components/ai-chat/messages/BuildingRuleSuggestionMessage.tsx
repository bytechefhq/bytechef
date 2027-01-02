import Button from '@/components/Button/Button';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {
    MAX_BUILDING_RULES,
    MAX_BUILDING_RULE_LENGTH,
} from '@/pages/automation/ai/building-rules/utils/buildingRuleLimits';
import invalidateBuildingRules from '@/pages/automation/ai/building-rules/utils/invalidateBuildingRules';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useBuildingRuleSuggestionStore} from '@/shared/components/ai-chat/stores/useBuildingRuleSuggestionStore';
import {
    BuildingRuleScope,
    useBuildingRuleGroupsQuery,
    useCreateBuildingRuleMutation,
} from '@/shared/middleware/graphql';
import {
    BUILDING_RULES_SETTINGS_PATH,
    ORGANIZATION_BUILDING_RULES_SETTINGS_PATH,
    PERSONAL_BUILDING_RULES_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';
import {DataMessagePartProps} from '@assistant-ui/react';
import {useQueryClient} from '@tanstack/react-query';
import {CheckIcon} from 'lucide-react';
import {useId, useState} from 'react';
import {Link} from 'react-router-dom';

export interface BuildingRuleSuggestionDataI {
    kind: 'building-rule-suggestion';
    projectId?: number;
    scope: string;
    suggestionId: string;
    text: string;
}

const SCOPE_LABELS: Record<BuildingRuleScope, string> = {
    [BuildingRuleScope.Organization]: 'Everybody in the organization',
    [BuildingRuleScope.Project]: 'Everybody in this project',
    [BuildingRuleScope.User]: 'Only me',
    [BuildingRuleScope.Workspace]: 'Everybody in this workspace',
};

const SCOPE_SETTINGS_PATHS: Record<BuildingRuleScope, string> = {
    [BuildingRuleScope.Organization]: ORGANIZATION_BUILDING_RULES_SETTINGS_PATH,
    [BuildingRuleScope.Project]: BUILDING_RULES_SETTINGS_PATH,
    [BuildingRuleScope.User]: PERSONAL_BUILDING_RULES_SETTINGS_PATH,
    [BuildingRuleScope.Workspace]: BUILDING_RULES_SETTINGS_PATH,
};

const SCOPES = [
    BuildingRuleScope.User,
    BuildingRuleScope.Project,
    BuildingRuleScope.Workspace,
    BuildingRuleScope.Organization,
];

const normalizeText = (text: string) => text.trim().replace(/\s+/g, ' ');

const BuildingRuleSuggestionMessage = ({data}: DataMessagePartProps<BuildingRuleSuggestionDataI>) => {
    const [selectedScope, setSelectedScope] = useState<BuildingRuleScope>();
    const [text, setText] = useState(data.text);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const outcome = useBuildingRuleSuggestionStore((state) => state.outcomes[data.suggestionId]);
    const setOutcome = useBuildingRuleSuggestionStore((state) => state.setOutcome);

    const queryClient = useQueryClient();

    const fieldIdPrefix = useId();

    const suggestedProjectId = data.projectId?.toString();
    const workspaceId = currentWorkspaceId?.toString();

    const {data: projectRuleGroupsData, isError: isProjectError} = useBuildingRuleGroupsQuery(
        {projectId: suggestedProjectId, workspaceId: workspaceId ?? ''},
        {enabled: workspaceId !== undefined && suggestedProjectId !== undefined}
    );

    const projectId = isProjectError ? undefined : suggestedProjectId;

    const {data: workspaceRuleGroupsData, isError: isWorkspaceError} = useBuildingRuleGroupsQuery(
        {workspaceId: workspaceId ?? ''},
        {enabled: workspaceId !== undefined && projectId === undefined}
    );

    const buildingRuleGroupsData = projectId === undefined ? workspaceRuleGroupsData : projectRuleGroupsData;
    const isError = projectId === undefined && isWorkspaceError;

    const createBuildingRuleMutation = useCreateBuildingRuleMutation({
        onError: () => queryClient.invalidateQueries({queryKey: ['buildingRuleGroups']}),
        onSuccess: () => {
            setOutcome(data.suggestionId, 'saved');

            return invalidateBuildingRules(queryClient);
        },
    });

    const buildingRuleGroups = buildingRuleGroupsData?.buildingRuleGroups ?? [];

    const editableScopes = SCOPES.filter((scope) =>
        buildingRuleGroups.some((buildingRuleGroup) => buildingRuleGroup.scope === scope && buildingRuleGroup.editable)
    );

    const scope =
        editableScopes.find((editableScope) => editableScope === selectedScope) ??
        editableScopes.find((editableScope) => editableScope === data.scope) ??
        BuildingRuleScope.User;

    const scopeBuildingRuleGroup = buildingRuleGroups.find((buildingRuleGroup) => buildingRuleGroup.scope === scope);

    const full = (scopeBuildingRuleGroup?.buildingRules.length ?? 0) >= MAX_BUILDING_RULES;

    const saved =
        outcome === 'saved' ||
        buildingRuleGroups.some(
            (buildingRuleGroup) =>
                buildingRuleGroup.scope === data.scope &&
                buildingRuleGroup.buildingRules.some(
                    (buildingRule) => normalizeText(buildingRule.text) === normalizeText(data.text)
                )
        );

    if (saved) {
        return (
            <div className="mt-2 flex items-center gap-2 text-sm text-muted-foreground">
                <CheckIcon className="size-4" />

                <span>Rule saved.</span>

                <Link className="underline" to={SCOPE_SETTINGS_PATHS[scope]}>
                    Building rules
                </Link>
            </div>
        );
    }

    if (outcome === 'dismissed') {
        return <div className="mt-2 text-sm text-muted-foreground">Rule not saved.</div>;
    }

    const handleSaveClick = () =>
        createBuildingRuleMutation.mutate({
            input: {
                projectId: scope === BuildingRuleScope.Project ? projectId : undefined,
                scope,
                text: text.trim(),
                workspaceId: scope === BuildingRuleScope.Workspace ? workspaceId : undefined,
            },
        });

    return (
        <fieldset className="mt-2 flex w-full min-w-0 flex-col gap-3 rounded-md border border-stroke-neutral-secondary p-3">
            <legend className="sr-only">Building rule suggestion</legend>

            <div className="flex flex-col gap-1 text-sm">
                <span className="font-medium">Save this as a building rule?</span>

                <span className="text-muted-foreground">
                    The assistants then follow it in every chat when they build workflows and agents.
                </span>
            </div>

            <div className="flex flex-col gap-1">
                <Label htmlFor={`${fieldIdPrefix}-text`}>Rule</Label>

                <Textarea
                    id={`${fieldIdPrefix}-text`}
                    maxLength={MAX_BUILDING_RULE_LENGTH}
                    onChange={(event) => setText(event.target.value)}
                    rows={2}
                    value={text}
                />
            </div>

            {editableScopes.length > 1 && (
                <div className="flex flex-col gap-1">
                    <Label htmlFor={`${fieldIdPrefix}-scope`}>Applies to</Label>

                    <Select onValueChange={(value) => setSelectedScope(value as BuildingRuleScope)} value={scope}>
                        <SelectTrigger className="w-full" id={`${fieldIdPrefix}-scope`}>
                            <SelectValue />
                        </SelectTrigger>

                        <SelectContent>
                            {editableScopes.map((editableScope) => (
                                <SelectItem key={editableScope} value={editableScope}>
                                    {SCOPE_LABELS[editableScope]}
                                </SelectItem>
                            ))}
                        </SelectContent>
                    </Select>
                </div>
            )}

            {full && (
                <div className="flex flex-wrap gap-1 text-xs text-destructive">
                    <span>{`There are already ${MAX_BUILDING_RULES} rules here. Delete or combine some first:`}</span>

                    <Link className="underline" to={SCOPE_SETTINGS_PATHS[scope]}>
                        Building rules
                    </Link>
                </div>
            )}

            {createBuildingRuleMutation.isError && !full && (
                <p className="text-xs text-destructive" role="alert">
                    The rule could not be saved. Try again.
                </p>
            )}

            {isError && (
                <div className="flex flex-wrap gap-1 text-xs text-destructive">
                    <span>The rules could not be loaded. Add this one here:</span>

                    <Link className="underline" to={SCOPE_SETTINGS_PATHS[scope]}>
                        Building rules
                    </Link>
                </div>
            )}

            <div className="flex gap-2">
                <Button
                    disabled={
                        !text.trim() ||
                        editableScopes.length === 0 ||
                        createBuildingRuleMutation.isPending ||
                        full ||
                        isError
                    }
                    label="Save rule"
                    onClick={handleSaveClick}
                />

                <Button label="Dismiss" onClick={() => setOutcome(data.suggestionId, 'dismissed')} variant="outline" />
            </div>
        </fieldset>
    );
};

export default BuildingRuleSuggestionMessage;
