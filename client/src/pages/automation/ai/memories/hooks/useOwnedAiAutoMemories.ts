import {
    AI_AUTO_MEMORY_TYPES,
    AI_AUTO_MEMORY_TYPE_META,
    AiAutoMemoryI,
    AiAutoMemoryPrincipalI,
    AiAutoMemoryPrincipalTypeType,
    AiAutoMemoryTypeType,
} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {useMemo} from 'react';

export type MemoryOwnerType = 'all' | 'deployments' | 'user';

export type MemoryTypeFilterValueType = AiAutoMemoryTypeType | 'ALL';

// AI Hub memories all belong to the signed-in user, so the User type says nothing about them.
const USER_OWNED_MEMORY_TYPES: AiAutoMemoryTypeType[] = ['FEEDBACK', 'PROJECT', 'REFERENCE'];

export const getMemoryTypes = (owner: MemoryOwnerType) =>
    owner === 'user' ? USER_OWNED_MEMORY_TYPES : AI_AUTO_MEMORY_TYPES;

export const getMemoryTypeFilterOptions = (
    owner: MemoryOwnerType
): {label: string; value: MemoryTypeFilterValueType}[] => [
    {label: 'All', value: 'ALL'},
    ...getMemoryTypes(owner).map((memoryType) => ({
        label: AI_AUTO_MEMORY_TYPE_META[memoryType].label,
        value: memoryType,
    })),
];

// Memories saved before the AI Hub types were limited can still be stored as User.
export const toOfferedMemoryType = (memoryType: AiAutoMemoryTypeType, memoryTypes: AiAutoMemoryTypeType[]) =>
    memoryTypes.includes(memoryType) ? memoryType : 'FEEDBACK';

const isOwnedBy = (principalType: AiAutoMemoryPrincipalTypeType, owner: MemoryOwnerType) =>
    owner === 'all' || (owner === 'user') === (principalType === 'USER');

export const useOwnedAiAutoMemories = (
    owner: MemoryOwnerType,
    memories: AiAutoMemoryI[] | undefined,
    principals: AiAutoMemoryPrincipalI[] | undefined,
    typeFilter: MemoryTypeFilterValueType = 'ALL'
) =>
    useMemo(
        () => ({
            memories: memories
                ?.filter((memory) => isOwnedBy(memory.principalType, owner))
                .map((memory) => ({
                    ...memory,
                    memoryType: toOfferedMemoryType(memory.memoryType, getMemoryTypes(owner)),
                }))
                .filter((memory) => owner !== 'user' || typeFilter === 'ALL' || memory.memoryType === typeFilter),
            principals:
                owner === 'user' ? [] : principals?.filter((principal) => isOwnedBy(principal.principalType, owner)),
        }),
        [memories, owner, principals, typeFilter]
    );
