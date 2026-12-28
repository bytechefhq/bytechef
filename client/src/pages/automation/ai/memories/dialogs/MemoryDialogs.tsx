import MemoryDeleteDialog from '@/pages/automation/ai/memories/dialogs/MemoryDeleteDialog';
import MemoryDetailDialog from '@/pages/automation/ai/memories/dialogs/MemoryDetailDialog';
import MemoryEditDialog from '@/pages/automation/ai/memories/dialogs/MemoryEditDialog';
import {AiAutoMemoryI, AiAutoMemoryTypeType} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {MemoryDialogTargetsI} from '@/pages/automation/ai/memories/hooks/useMemoryDialogTargets';

interface MemoryDialogsProps {
    dialogTargets: MemoryDialogTargetsI<AiAutoMemoryI>;
    environmentId: number;
    memoryTypes?: AiAutoMemoryTypeType[];
    workspaceId: number;
}

const MemoryDialogs = ({dialogTargets, environmentId, memoryTypes, workspaceId}: MemoryDialogsProps) => {
    const {deleteTarget, editTarget, editTargetId, setDeleteTargetId, setEditTargetId, setViewTargetId, viewTarget} =
        dialogTargets;

    return (
        <>
            <MemoryDetailDialog
                memory={viewTarget}
                onClose={() => setViewTargetId(null)}
                open={viewTarget !== null}
                workspaceId={workspaceId}
            />

            <MemoryEditDialog
                environmentId={environmentId}
                memory={editTarget}
                memoryTypes={memoryTypes}
                onClose={() => setEditTargetId(null)}
                open={editTargetId !== null}
                workspaceId={workspaceId}
            />

            <MemoryDeleteDialog
                environmentId={environmentId}
                memory={deleteTarget}
                onClose={() => setDeleteTargetId(null)}
                open={deleteTarget !== null}
                workspaceId={workspaceId}
            />
        </>
    );
};

export default MemoryDialogs;
