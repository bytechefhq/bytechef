import PageLoader from '@/components/PageLoader';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import ComponentRulesTab from '@/ee/pages/settings/automation/ai/rules/ComponentRulesTab';
import ComponentRules2 from '@/ee/pages/settings/automation/ai/rules2/ComponentRules2';
import {useGetWorkspacesQuery} from '@/ee/shared/queries/automation/workspaces.queries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useState} from 'react';

const AgentRulesTab = () => {
    const [selectedWorkspaceId, setSelectedWorkspaceId] = useState<string | undefined>();

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const {data: workspaces = [], error, isLoading} = useGetWorkspacesQuery();

    const initialWorkspace = workspaces.find((workspace) => workspace.id === currentWorkspaceId) ?? workspaces[0];

    const workspaceId = selectedWorkspaceId ?? initialWorkspace?.id?.toString();

    const workspaceSelect = workspaces.length > 1 && (
        <Select onValueChange={setSelectedWorkspaceId} value={workspaceId}>
            <SelectTrigger aria-label="Workspace" className="h-8 w-44">
                <SelectValue />
            </SelectTrigger>

            <SelectContent>
                {workspaces.map((workspace) => (
                    <SelectItem key={workspace.id} value={String(workspace.id)}>
                        {workspace.name}
                    </SelectItem>
                ))}
            </SelectContent>
        </Select>
    );

    return (
        <PageLoader errors={[error]} loading={isLoading}>
            {isFeatureFlagEnabled('ff-7980') ? (
                <ComponentRules2 key={workspaceId} workspaceId={workspaceId} workspaceSelect={workspaceSelect} />
            ) : (
                <div className="flex w-full flex-1 flex-col px-6 pb-4 3xl:mx-auto 3xl:w-4/5">
                    {workspaceSelect}

                    <ComponentRulesTab key={workspaceId} workspaceId={workspaceId} />
                </div>
            )}
        </PageLoader>
    );
};

export default AgentRulesTab;
