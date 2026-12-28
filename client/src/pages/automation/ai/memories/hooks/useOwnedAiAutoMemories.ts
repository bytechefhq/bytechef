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

interface MemoryTypeFilterOptionI {
    label: string;
    value: MemoryTypeFilterValueType;
}

const TYPE_FILTER_OPTIONS: MemoryTypeFilterOptionI[] = [
    {label: 'All', value: 'ALL'},
    ...AI_AUTO_MEMORY_TYPES.map((memoryType) => ({
        label: AI_AUTO_MEMORY_TYPE_META[memoryType].label,
        value: memoryType,
    })),
];

// AI Hub memories all belong to the signed-in user and none to a project, so both labels would mislead there.
const USER_OWNED_TYPE_FILTER_OPTIONS = TYPE_FILTER_OPTIONS.filter(
    (option) => option.value !== 'PROJECT' && option.value !== 'USER'
);

export const getMemoryTypeFilterOptions = (owner: MemoryOwnerType) =>
    owner === 'user' ? USER_OWNED_TYPE_FILTER_OPTIONS : TYPE_FILTER_OPTIONS;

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
