import {
    AI_HUB_CHATS_QUERY_KEY,
    AI_HUB_CHAT_GRANTS_QUERY_KEY,
    type AiHubChatI,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {
    type ResourceVisibilityValueType,
    type WorkspaceMemberI,
} from '@/shared/components/visibility/ResourceVisibilityPicker';
import {
    AiHubChatParticipation,
    AiHubChatVisibility,
    useAiHubChatGrantsQuery,
    useGrantAiHubChatAccessMutation,
    useRevokeAiHubChatAccessMutation,
    useSetAiHubChatVisibilityMutation,
    useWorkspaceUsersQuery,
} from '@/shared/middleware/graphql';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useQueryClient} from '@tanstack/react-query';

const NO_GRANTS: Array<{displayName: string; id: string}> = [];

interface UseAiHubChatSharingPropsI {
    chat: AiHubChatI;
    workspaceId: number;
}

export function useAiHubChatSharing({chat, workspaceId}: UseAiHubChatSharingPropsI) {
    const currentUserId = useAuthenticationStore((state) => state.account?.id);

    const queryClient = useQueryClient();

    const participation = chat.participation ?? AiHubChatParticipation.View;
    const visibility = chat.visibility ?? AiHubChatVisibility.Private;

    const identifiers = {chatId: String(chat.id), workspaceId: String(workspaceId)};

    const refreshSharing = () =>
        Promise.all([
            queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY}),
            queryClient.invalidateQueries({queryKey: AI_HUB_CHAT_GRANTS_QUERY_KEY}),
        ]);

    const grantAccessMutation = useGrantAiHubChatAccessMutation({onSettled: refreshSharing});
    const revokeAccessMutation = useRevokeAiHubChatAccessMutation({onSettled: refreshSharing});
    const setVisibilityMutation = useSetAiHubChatVisibilityMutation({onSettled: refreshSharing});

    const {data: chatGrantsData, isLoading: chatGrantsLoading} = useAiHubChatGrantsQuery(identifiers, {
        enabled: visibility === AiHubChatVisibility.Private,
    });

    const {data: workspaceUsersData} = useWorkspaceUsersQuery({workspaceId: String(workspaceId)});

    const chatGrants =
        visibility === AiHubChatVisibility.Private ? (chatGrantsData?.aiHubChatGrants ?? NO_GRANTS) : NO_GRANTS;

    const grantedUserIds = chatGrants.map((chatGrant) => Number(chatGrant.id));

    const colleagues: WorkspaceMemberI[] = (workspaceUsersData?.workspaceUsers ?? [])
        .map((workspaceUser) => ({
            label: workspaceUser.user?.email ?? `User ${workspaceUser.userId}`,
            userId: Number(workspaceUser.userId),
        }))
        .filter((member) => member.userId !== currentUserId);

    const otherGrantees: WorkspaceMemberI[] = chatGrants
        .filter((chatGrant) => !colleagues.some((member) => member.userId === Number(chatGrant.id)))
        .map((chatGrant) => ({label: chatGrant.displayName, userId: Number(chatGrant.id)}));

    const changeGrantedUserIds = (nextUserIds: number[]) => {
        grantedUserIds
            .filter((userId) => !nextUserIds.includes(userId))
            .forEach((userId) => revokeAccessMutation.mutate({...identifiers, userId: String(userId)}));

        nextUserIds
            .filter((userId) => !grantedUserIds.includes(userId))
            .forEach((userId) => grantAccessMutation.mutate({...identifiers, userId: String(userId)}));
    };

    const changeParticipation = (nextParticipation: AiHubChatParticipation) => {
        if (nextParticipation !== participation) {
            setVisibilityMutation.mutate({...identifiers, participation: nextParticipation, visibility});
        }
    };

    const changeVisibility = (nextVisibility: ResourceVisibilityValueType) => {
        if (nextVisibility === visibility) {
            return;
        }

        queryClient.removeQueries({queryKey: AI_HUB_CHAT_GRANTS_QUERY_KEY});

        setVisibilityMutation.mutate({
            ...identifiers,
            participation,
            visibility: nextVisibility === 'WORKSPACE' ? AiHubChatVisibility.Workspace : AiHubChatVisibility.Private,
        });
    };

    return {
        changeGrantedUserIds,
        changeParticipation,
        changeVisibility,
        grantedUserIds,
        isLoading: chatGrantsLoading,
        isPending: grantAccessMutation.isPending || revokeAccessMutation.isPending || setVisibilityMutation.isPending,
        isShared: visibility === AiHubChatVisibility.Workspace || grantedUserIds.length > 0,
        participation,
        visibility,
        workspaceMembers: [...colleagues, ...otherGrantees],
    };
}
