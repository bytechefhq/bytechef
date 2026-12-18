import {
    AiAutoMemoryI,
    AiAutoMemoryPrincipalI,
    AiAutoMemoryPrincipalTypeType,
} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {useMemo} from 'react';

export type MemoryOwnerType = 'all' | 'deployments' | 'user';

const isOwnedBy = (principalType: AiAutoMemoryPrincipalTypeType, owner: MemoryOwnerType) =>
    owner === 'all' || (owner === 'user') === (principalType === 'USER');

export const useOwnedAiAutoMemories = (
    owner: MemoryOwnerType,
    memories: AiAutoMemoryI[] | undefined,
    principals: AiAutoMemoryPrincipalI[] | undefined
) =>
    useMemo(
        () => ({
            memories: memories?.filter((memory) => isOwnedBy(memory.principalType, owner)),
            principals:
                owner === 'user' ? [] : principals?.filter((principal) => isOwnedBy(principal.principalType, owner)),
        }),
        [memories, owner, principals]
    );
