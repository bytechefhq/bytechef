import {UnreadSourcesI} from '@/pages/automation/apps/components/ProjectAppPublishReview';
import useAppManagePermission from '@/pages/automation/apps/hooks/useAppManagePermission';
import useByteChefAppPublishSources from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import useShownPublishSources from '@/pages/automation/apps/hooks/useShownPublishSources';
import {isAppPublishRefusal} from '@/pages/automation/apps/utils/appErrors';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useEeEdition from '@/shared/edition/useEeEdition';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {AppPublishReviewState, useProjectAppPublishReviewQuery} from '@/shared/middleware/graphql';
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

    const unreadAppIds = useMemo(
        () =>
            reviews
                .filter((review) => review.state === AppPublishReviewState.SourceUnread)
                .map((review) => review.appId),
        [reviews]
    );

    const contentKeys = useMemo(
        () =>
            reviews.flatMap((review) =>
                review.contentKey && review.state !== AppPublishReviewState.SourceUnread ? [review.contentKey] : []
            ),
        [reviews]
    );

    const permission = useAppManagePermission(currentWorkspaceId, unreadAppIds.length > 0);

    const sourceStates = useByteChefAppPublishSources(unreadAppIds, permission.canManage);

    const {
        clearConfirmations,
        confirmedAppIds,
        failedAppIds,
        onConfirmedChange,
        onOpenChange,
        onShowFailed,
        onShown,
        openAppId,
        shownAppIds,
    } = useShownPublishSources(sourceStates);

    const acknowledgedContentKeys = useMemo(
        () => contentKeys.filter((contentKey) => checkedContentKeys.includes(contentKey)),
        [checkedContentKeys, contentKeys]
    );

    const acknowledgedUnreadKeys = confirmedAppIds.flatMap(
        (appId) => sourceStates.get(appId)?.publishSource?.contentKey ?? []
    );

    const reviewFailed = queryEnabled && data === undefined && isError;
    const reviewPending = queryEnabled && data === undefined && !isError;

    const blocked =
        reviewPending ||
        acknowledgedContentKeys.length < contentKeys.length ||
        unreadAppIds.some(
            (appId) => !confirmedAppIds.includes(appId) && sourceStates.get(appId)?.publishSource?.contentKey !== null
        );

    const toggleContentKey = useCallback(
        (contentKey: string, checked: boolean) =>
            setCheckedContentKeys((previousContentKeys) =>
                checked
                    ? [...previousContentKeys, contentKey]
                    : previousContentKeys.filter((previousContentKey) => previousContentKey !== contentKey)
            ),
        []
    );

    const handlePublishError = async (error: unknown) => {
        if (await isAppPublishRefusal(error)) {
            setCheckedContentKeys([]);
            clearConfirmations();

            void refetch();

            sourceStates.forEach((sourceState) => sourceState.retry());
        }
    };

    const unreadSources: UnreadSourcesI | undefined =
        unreadAppIds.length > 0
            ? {
                  ...permission,
                  confirmedAppIds,
                  failedAppIds,
                  onConfirmedChange,
                  onOpenChange,
                  onShowFailed,
                  onShown,
                  openAppId,
                  shownAppIds,
                  sourceStates,
                  workspaceId: String(currentWorkspaceId),
              }
            : undefined;

    return {
        acknowledgedContentKeys,
        acknowledgedUnreadKeys,
        blocked,
        handlePublishError,
        reviewFailed,
        reviews,
        toggleContentKey,
        unreadSources,
    };
};

export default useProjectAppPublishReview;
