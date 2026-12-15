import {KnowledgeBase, KnowledgeBaseDocument, useKnowledgeBaseQuery} from '@/shared/middleware/graphql';
import {useParams} from 'react-router-dom';

interface UseKnowledgeBaseResultI {
    documents: KnowledgeBaseDocument[];
    error: unknown;
    failureReason: unknown;
    isLoading: boolean;
    knowledgeBase: (KnowledgeBase & {documents: KnowledgeBaseDocument[]}) | undefined;
    knowledgeBaseId: string;
}

export default function useKnowledgeBase(id?: string): UseKnowledgeBaseResultI {
    const {id: routeId} = useParams<{id: string}>();

    const knowledgeBaseId = id ?? routeId ?? '';

    const {data, error, failureReason, isLoading} = useKnowledgeBaseQuery(
        {id: knowledgeBaseId},
        {
            enabled: !!knowledgeBaseId,
        }
    );

    const knowledgeBase = data?.knowledgeBase ?? undefined;
    const documents = (knowledgeBase?.documents ?? []).filter((doc): doc is NonNullable<typeof doc> => doc !== null);

    const knowledgeBaseWithDocuments = knowledgeBase
        ? {
              ...knowledgeBase,
              documents,
          }
        : undefined;

    return {
        documents,
        error,
        failureReason,
        isLoading,
        knowledgeBase: knowledgeBaseWithDocuments,
        knowledgeBaseId,
    };
}
