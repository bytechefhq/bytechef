import {getArtifactIcon} from '@/ee/pages/automation/ai-hub/artifacts/artifactIcons';
import {
    closeArtifactTab,
    handleArtifactQuickOpen,
    isArtifactClickable,
} from '@/ee/pages/automation/ai-hub/artifacts/artifactOpen';
import {AI_HUB_CHAT_ARTIFACTS_QUERY_KEY, AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {useAiHubChatAccess} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useDeleteAiHubChatArtifactMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {XIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

interface AiHubArtifactRowPropsI {
    artifact: AiHubChatArtifactI;
}

const AiHubArtifactRow = ({artifact}: AiHubArtifactRowPropsI) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {isOwner} = useAiHubChatAccess();

    const queryClient = useQueryClient();

    const deleteMutation = useDeleteAiHubChatArtifactMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: AI_HUB_CHAT_ARTIFACTS_QUERY_KEY});
        },
    });

    const clickable = isArtifactClickable(artifact);

    const handleRemove = () => {
        closeArtifactTab(artifact);

        deleteMutation.mutate({
            input: {
                artifactId: artifact.id,
                workspaceId: String(currentWorkspaceId),
            },
        });
    };

    const label = (
        <>
            {getArtifactIcon(artifact.type)}

            <span className="min-w-0 flex-1 truncate text-xs text-foreground">{artifact.artifactName}</span>
        </>
    );

    return (
        <div className={twMerge('group flex items-center gap-1.5 rounded px-1.5 py-1', clickable && 'hover:bg-accent')}>
            {clickable ? (
                <button
                    className="flex min-w-0 flex-1 items-center gap-1.5 text-left"
                    onClick={() => handleArtifactQuickOpen(artifact)}
                    type="button"
                >
                    {label}
                </button>
            ) : (
                <div className="flex min-w-0 flex-1 items-center gap-1.5">{label}</div>
            )}

            {isOwner && (
                <button
                    aria-label={`Remove ${artifact.artifactName}`}
                    className="shrink-0 rounded p-0.5 text-muted-foreground opacity-0 group-hover:opacity-100 hover:bg-muted hover:text-foreground focus-visible:opacity-100"
                    disabled={deleteMutation.isPending}
                    onClick={handleRemove}
                    type="button"
                >
                    <XIcon className="size-3" />
                </button>
            )}
        </div>
    );
};

export default AiHubArtifactRow;
