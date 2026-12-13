import {findMemory} from '@/pages/automation/ai/memories/components/memoriesTableUtils';
import {AiAutoMemoryI} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {useMemo, useState} from 'react';

export interface MemoryDialogTargetsI<MemoryType extends AiAutoMemoryI> {
    deleteTarget: MemoryType | null;
    editTarget: MemoryType | null;
    editTargetId: number | null;
    setDeleteTargetId: (memoryId: number | null) => void;
    setEditTargetId: (memoryId: number | null) => void;
    setViewTargetId: (memoryId: number | null) => void;
    viewTarget: MemoryType | null;
}

export default function useMemoryDialogTargets<MemoryType extends AiAutoMemoryI>(
    memories: MemoryType[] | undefined
): MemoryDialogTargetsI<MemoryType> {
    const [deleteTargetId, setDeleteTargetId] = useState<number | null>(null);
    const [editTargetId, setEditTargetId] = useState<number | null>(null);
    const [viewTargetId, setViewTargetId] = useState<number | null>(null);

    const deleteTarget = useMemo(() => findMemory(memories, deleteTargetId), [deleteTargetId, memories]);
    const editTarget = useMemo(() => findMemory(memories, editTargetId), [editTargetId, memories]);
    const viewTarget = useMemo(() => findMemory(memories, viewTargetId), [memories, viewTargetId]);

    return {
        deleteTarget,
        editTarget,
        editTargetId,
        setDeleteTargetId,
        setEditTargetId,
        setViewTargetId,
        viewTarget,
    };
}
