import {type AiAutoMemoryI, type AiAutoMemoryPrincipalI} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import {type MemoryOwnerType, useOwnedAiAutoMemories} from '../useOwnedAiAutoMemories';

const memories = [
    {id: 'user-memory', principalType: 'USER'},
    {id: 'deployment-memory', principalType: 'PROJECT_DEPLOYMENT'},
] as unknown as AiAutoMemoryI[];

const principals = [
    {principalId: '1', principalType: 'USER'},
    {principalId: '2', principalType: 'PROJECT_DEPLOYMENT'},
] as unknown as AiAutoMemoryPrincipalI[];

describe('useOwnedAiAutoMemories', () => {
    it.each([
        ['all', [0, 1], [0, 1]],
        ['deployments', [1], [1]],
        ['user', [0], [0]],
    ] as [MemoryOwnerType, number[], number[]][])(
        'keeps the memories and owners of %s',
        (owner, memoryIndexes, principalIndexes) => {
            const {result} = renderHook(() => useOwnedAiAutoMemories(owner, memories, principals));

            expect(result.current.memories).toEqual(memoryIndexes.map((index) => memories[index]));
            expect(result.current.principals).toEqual(principalIndexes.map((index) => principals[index]));
        }
    );
});
