import {useDeleteKnowledgeBaseMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useNavigate} from 'react-router-dom';
import {toast} from 'sonner';

import useKnowledgeBasesListPath from './useKnowledgeBasesListPath';

interface UseKnowledgeBaseDeleteAlertDialogProps {
    knowledgeBaseId: string;
    onClose: () => void;
    onDeleted?: () => void;
}

export default function useKnowledgeBaseDeleteAlertDialog({
    knowledgeBaseId,
    onClose,
    onDeleted,
}: UseKnowledgeBaseDeleteAlertDialogProps) {
    const navigate = useNavigate();
    const queryClient = useQueryClient();
    const listPath = useKnowledgeBasesListPath();

    const deleteKnowledgeBaseMutation = useDeleteKnowledgeBaseMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['knowledgeBases']});

            toast('Knowledge base deleted successfully.');

            if (onDeleted) {
                onDeleted();

                return;
            }

            void navigate(listPath);
        },
    });

    const handleDeleteClick = () => {
        deleteKnowledgeBaseMutation.mutate({id: knowledgeBaseId});

        onClose();
    };

    const handleCancelClick = () => {
        onClose();
    };

    return {
        handleCancelClick,
        handleDeleteClick,
        isDeleting: deleteKnowledgeBaseMutation.isPending,
    };
}
