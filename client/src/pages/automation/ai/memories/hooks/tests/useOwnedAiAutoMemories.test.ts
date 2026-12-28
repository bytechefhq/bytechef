import {type AiAutoMemoryI, type AiAutoMemoryPrincipalI} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {renderHook} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import {type MemoryOwnerType, useOwnedAiAutoMemories} from '../useOwnedAiAutoMemories';

const memories = [
    {id: 'user-memory', memoryType: 'FEEDBACK', principalType: 'USER'},
    {id: 'deployment-memory', memoryType: 'PROJECT', principalType: 'PROJECT_DEPLOYMENT'},
] as unknown as AiAutoMemoryI[];

const principals = [
    {principalId: '1', principalType: 'USER'},
    {principalId: '2', principalType: 'PROJECT_DEPLOYMENT'},
] as unknown as AiAutoMemoryPrincipalI[];

describe('useOwnedAiAutoMemories', () => {
    it.each([
        ['all', [0, 1], [0, 1]],
        ['deployments', [1], [1]],
        ['user', [0], []],
    ] as [MemoryOwnerType, number[], number[]][])(
        'keeps the memories and owners of %s',
        (owner, memoryIndexes, principalIndexes) => {
            const {result} = renderHook(() => useOwnedAiAutoMemories(owner, memories, principals));

            expect(result.current.memories).toEqual(memoryIndexes.map((index) => memories[index]));
            expect(result.current.principals).toEqual(principalIndexes.map((index) => principals[index]));
        }
    );

    it('lists user memories stored as User or Project as Feedback, and filters by the listed type', () => {
        const userMemories = (['USER', 'PROJECT', 'FEEDBACK', 'REFERENCE'] as const).map((memoryType) => ({
            id: memoryType,
            memoryType,
            principalType: 'USER',
        })) as unknown as AiAutoMemoryI[];

        const {result} = renderHook(() => useOwnedAiAutoMemories('user', userMemories, [], 'FEEDBACK'));

        expect(result.current.memories?.map(({id, memoryType}) => [id, memoryType])).toEqual([
            ['USER', 'FEEDBACK'],
            ['PROJECT', 'FEEDBACK'],
            ['FEEDBACK', 'FEEDBACK'],
        ]);
    });
});
