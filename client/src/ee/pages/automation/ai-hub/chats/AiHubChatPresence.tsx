import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Avatar, AvatarFallback} from '@/components/ui/avatar';
import {type AiHubChatStatusI} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {useAiHubChatPresenceStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatPresenceStore';
import {useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';

const MAX_AVATARS = 4;

const getInitials = (displayName: string): string => {
    const nameParts = displayName.split(' ').filter(Boolean);

    return nameParts
        .slice(0, 2)
        .map((namePart) => namePart[0])
        .join('')
        .toUpperCase();
};

const getActivityText = (
    {activeRunUserId, activeRunUserName, presence = []}: AiHubChatStatusI,
    currentUserId: number | undefined
) => {
    if (activeRunUserName && activeRunUserId !== currentUserId) {
        return `Replying to ${activeRunUserName}`;
    }

    const typingPeople = presence.filter((person) => person.typing);

    if (typingPeople.length === 0) {
        return undefined;
    }

    return typingPeople.length === 1 ? `${typingPeople[0].displayName} is typing` : 'Several people are typing';
};

interface PresenceAvatarProps {
    names: string;
    text: string;
}

const PresenceAvatar = ({names, text}: PresenceAvatarProps) => (
    <li>
        <Tooltip>
            <TooltipTrigger aria-label={names} className="block cursor-default rounded-full" type="button">
                <Avatar className="size-6 ring-2 ring-background">
                    <AvatarFallback className="text-xs">{text}</AvatarFallback>
                </Avatar>
            </TooltipTrigger>

            <TooltipContent>{names}</TooltipContent>
        </Tooltip>
    </li>
);

const AiHubChatPresence = () => {
    const chatStatus = useAiHubChatPresenceStore((state) => state.chatStatus);
    const currentUserId = useAuthenticationStore((state) => state.account?.id);
    const threadId = useAiHubStore((state) => state.chatId);

    if (chatStatus == null || chatStatus.threadId !== threadId) {
        return null;
    }

    const presence = chatStatus.presence ?? [];
    const hiddenPeople = presence.slice(MAX_AVATARS);

    return (
        <div className="flex min-w-0 items-center gap-2">
            <span className="truncate text-xs text-muted-foreground" role="status">
                {getActivityText(chatStatus, currentUserId)}
            </span>

            {presence.length > 0 && (
                <ul aria-label="People in this chat" className="flex shrink-0 -space-x-1.5">
                    {presence.slice(0, MAX_AVATARS).map((person) => (
                        <PresenceAvatar
                            key={person.userId}
                            names={person.displayName}
                            text={getInitials(person.displayName)}
                        />
                    ))}

                    {hiddenPeople.length > 0 && (
                        <PresenceAvatar
                            names={hiddenPeople.map((person) => person.displayName).join(', ')}
                            text={`+${hiddenPeople.length}`}
                        />
                    )}
                </ul>
            )}
        </div>
    );
};

export default AiHubChatPresence;
