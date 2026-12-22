import {isAppPublishRefusal} from '@/pages/automation/apps/utils/appErrors';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useEeEdition from '@/shared/edition/useEeEdition';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useProjectAppPublishReviewQuery} from '@/shared/middleware/graphql';
import {useCallback, useMemo, useState} from 'react';

const useProjectAppPublishReview = (projectId: number | undefined, enabled = true) => {
    const [checkedContentKeys, setCheckedContentKeys] = useState<string[]>([]);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const appsEnabled = useEeEdition();

    const canPublishProject = useHasWorkspaceScope(currentWorkspaceId, 'PROJECT_PUBLISH');

    const queryEnabled = appsEnabled && canPublishProject && enabled && projectId !== undefined;

    const {data, isError, refetch} = useProjectAppPublishReviewQuery(
        {projectId: String(projectId)},
        {enabled: queryEnabled}
    );

    const reviews = useMemo(() => (queryEnabled ? (data?.projectAppPublishReview ?? []) : []), [data, queryEnabled]);

    const acknowledgedContentKeys = useMemo(
        () =>
            reviews.flatMap((review) =>
                review.contentKey && checkedContentKeys.includes(review.contentKey) ? [review.contentKey] : []
            ),
        [checkedContentKeys, reviews]
    );

    const reviewFailed = queryEnabled && data === undefined && isError;
    const reviewPending = queryEnabled && data === undefined && !isError;

    const blocked =
        reviewPending ||
        reviews.some((review) => review.contentKey && !acknowledgedContentKeys.includes(review.contentKey));

    const toggleContentKey = useCallback(
        (contentKey: string, checked: boolean) =>
            setCheckedContentKeys((previousContentKeys) =>
                checked
                    ? [...previousContentKeys, contentKey]
                    : previousContentKeys.filter((previousContentKey) => previousContentKey !== contentKey)
            ),
        []
    );

    const handlePublishError = useCallback(
        async (error: unknown) => {
            if (await isAppPublishRefusal(error)) {
                setCheckedContentKeys([]);

                void refetch();
            }
        },
        [refetch]
    );

    return {acknowledgedContentKeys, blocked, handlePublishError, reviewFailed, reviews, toggleContentKey};
};

export default useProjectAppPublishReview;
