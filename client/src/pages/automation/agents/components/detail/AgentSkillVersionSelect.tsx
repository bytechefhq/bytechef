import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import {AiAgentElement, useAiSkillVersionsQuery, useUpdateAiAgentElementMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {toast} from 'sonner';

const LATEST = 'latest';

interface AgentSkillVersionSelectProps {
    element: AiAgentElement;
    skillId: string;
    skillName: string;
}

const AgentSkillVersionSelect = ({element, skillId, skillName}: AgentSkillVersionSelectProps) => {
    const {data} = useAiSkillVersionsQuery({id: skillId});

    const queryClient = useQueryClient();

    const updateAiAgentElementMutation = useUpdateAiAgentElementMutation({
        onError: (error) => toast.error(error instanceof Error ? error.message : 'Failed to change the version.'),
        onSuccess: () => invalidateAgentQueries(queryClient),
    });

    const pinnedVersion = element.parameters?.version == null ? undefined : Number(element.parameters.version);

    const versions = data?.aiSkillVersions.map(({version}) => version) ?? [];

    const pinnedVersionMissing = pinnedVersion !== undefined && !versions.includes(pinnedVersion);

    const handleValueChange = (value: string) =>
        updateAiAgentElementMutation.mutate({
            input: {id: element.id, parameters: value === LATEST ? {} : {version: Number(value)}},
        });

    return (
        <Select
            disabled={updateAiAgentElementMutation.isPending}
            onValueChange={handleValueChange}
            value={pinnedVersion === undefined ? LATEST : String(pinnedVersion)}
        >
            <SelectTrigger aria-label={`Version of ${skillName}`} className="w-32">
                <SelectValue />
            </SelectTrigger>

            <SelectContent>
                <SelectItem value={LATEST}>Latest</SelectItem>

                {pinnedVersionMissing && (
                    <SelectItem value={String(pinnedVersion)}>
                        {data ? `V${pinnedVersion} (deleted)` : `V${pinnedVersion}`}
                    </SelectItem>
                )}

                {versions.map((version) => (
                    <SelectItem key={version} value={String(version)}>
                        {`V${version}`}
                    </SelectItem>
                ))}
            </SelectContent>
        </Select>
    );
};

export default AgentSkillVersionSelect;
