import Button from '@/components/Button/Button';
import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import ByteChefAppPublishSource from '@/pages/automation/apps/components/ByteChefAppPublishSource';
import {AppManagePermissionI} from '@/pages/automation/apps/hooks/useAppManagePermission';
import {ByteChefAppPublishSourceStateI} from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import {AppPublishReviewState, ProjectAppPublishReviewQuery} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';
import {useId} from 'react';

export const SOURCE_REVIEW_POPOVER_CLASS_NAME = 'w-[min(56rem,calc(100vw-2rem))]';

type ProjectAppPublishReviewType = ProjectAppPublishReviewQuery['projectAppPublishReview'][number];

const REVIEW_STATE_DESCRIPTIONS: Record<AppPublishReviewState, string> = {
    [AppPublishReviewState.AgentMissing]: 'An agent it needs is not in the draft of the project.',
    [AppPublishReviewState.Changed]: 'Its draft changed since it was accepted.',
    [AppPublishReviewState.LeftOut]: 'Left out: its draft was never accepted.',
    [AppPublishReviewState.Published]: 'Published with the project.',
    [AppPublishReviewState.SourceUnread]: 'The assistant wrote this source and nobody has read it yet.',
    [AppPublishReviewState.WorkflowMissing]: 'A workflow it needs is not in the draft of the project.',
};

const ACKNOWLEDGE_LABELS: Partial<Record<AppPublishReviewState, {checkbox: string; consequence: string}>> = {
    [AppPublishReviewState.AgentMissing]: {
        checkbox: 'Publish anyway',
        consequence: 'Allowing this publishes it anyway.',
    },
    [AppPublishReviewState.Changed]: {
        checkbox: 'Publish with the last accepted version',
        consequence: 'Allowing this publishes it with the last accepted version.',
    },
    [AppPublishReviewState.WorkflowMissing]: {
        checkbox: 'Publish anyway',
        consequence: 'Allowing this publishes it anyway.',
    },
};

const describeReview = ({details, state}: ProjectAppPublishReviewType) =>
    state === AppPublishReviewState.SourceUnread
        ? REVIEW_STATE_DESCRIPTIONS[state]
        : toVisibleName(details || REVIEW_STATE_DESCRIPTIONS[state]);

export interface UnreadSourcesI extends AppManagePermissionI {
    confirmedAppIds?: string[];
    onConfirmedChange?: (appId: string, confirmed: boolean) => void;
    failedAppIds: string[];
    onOpenChange: (appId: string, open: boolean) => void;
    onShowFailed: (appId: string) => void;
    onShown: (appId: string) => void;
    openAppId?: string;
    shownAppIds: string[];
    sourceStates: Map<string, ByteChefAppPublishSourceStateI>;
    workspaceId: string;
}

interface UnreadSourceProps {
    appId: string;
    appName: string;
    unreadSources: UnreadSourcesI;
}

const UnreadSource = ({appId, appName, unreadSources}: UnreadSourceProps) => {
    const {
        canManage,
        confirmedAppIds = [],
        failedAppIds,
        onConfirmedChange,
        onOpenChange,
        onShowFailed,
        onShown,
        openAppId,
        permissionFailed,
        permissionPending,
        retryPermission,
        shownAppIds,
        sourceStates,
        workspaceId,
    } = unreadSources;

    if (permissionFailed) {
        return (
            <div className="mt-2 flex items-center gap-2" role="alert">
                <span className="text-content-destructive-primary">Your permissions could not be checked.</span>

                <Button label="Retry" onClick={retryPermission} size="sm" type="button" variant="outline" />
            </div>
        );
    }

    if (permissionPending) {
        return <p className="mt-2 text-content-neutral-secondary">Checking your permissions.</p>;
    }

    if (!canManage) {
        return (
            <p className="mt-2 text-content-neutral-secondary">
                Only someone who can manage apps in Development can confirm this source. Ask one of them to publish the
                project.
            </p>
        );
    }

    return (
        <ByteChefAppPublishSource
            appName={appName}
            confirmation={
                onConfirmedChange && {
                    checked: confirmedAppIds.includes(appId),
                    onCheckedChange: (checked) => onConfirmedChange(appId, checked),
                }
            }
            onOpenChange={sourceStates.size > 1 ? (open) => onOpenChange(appId, open) : undefined}
            onShowFailed={() => onShowFailed(appId)}
            onShown={() => onShown(appId)}
            open={openAppId === appId}
            showFailed={failedAppIds.includes(appId)}
            shown={shownAppIds.includes(appId)}
            sourceState={sourceStates.get(appId)}
            workspaceId={workspaceId}
        />
    );
};

interface ReviewRowProps extends Pick<
    ProjectAppPublishReviewProps,
    'acknowledgedContentKeys' | 'onContentKeyChange' | 'unreadSources'
> {
    review: ProjectAppPublishReviewType;
}

const ReviewRow = ({acknowledgedContentKeys = [], onContentKeyChange, review, unreadSources}: ReviewRowProps) => {
    const checkboxId = useId();

    const {contentKey} = review;

    const acknowledgeLabels = contentKey ? ACKNOWLEDGE_LABELS[review.state] : undefined;

    return (
        <li className="rounded-md border border-stroke-neutral-secondary p-2 text-sm">
            <p className="font-medium break-words">
                <bdi>{toVisibleName(review.name)}</bdi>
            </p>

            <p className="break-words text-content-neutral-secondary">{describeReview(review)}</p>

            {review.needsAcceptedAfterSource && (
                <p className="text-content-warning-primary">
                    Its needs were accepted after its source, so the last accepted version may not fit together.
                </p>
            )}

            {review.state === AppPublishReviewState.SourceUnread && unreadSources && (
                <UnreadSource appId={review.appId} appName={toVisibleName(review.name)} unreadSources={unreadSources} />
            )}

            {acknowledgeLabels && contentKey && !onContentKeyChange && (
                <p className="text-content-warning-primary">{acknowledgeLabels.consequence}</p>
            )}

            {acknowledgeLabels && contentKey && onContentKeyChange && (
                <div className="mt-2 flex items-center gap-2">
                    <Checkbox
                        checked={acknowledgedContentKeys.includes(contentKey)}
                        id={checkboxId}
                        onCheckedChange={(checked) => onContentKeyChange(contentKey, checked === true)}
                    />

                    <Label className="font-normal" htmlFor={checkboxId}>
                        {acknowledgeLabels.checkbox}
                    </Label>
                </div>
            )}
        </li>
    );
};

interface ProjectAppPublishReviewProps {
    acknowledgedContentKeys?: string[];
    onContentKeyChange?: (contentKey: string, checked: boolean) => void;
    reviewFailed?: boolean;
    reviews: ProjectAppPublishReviewType[];
    unreadSources?: UnreadSourcesI;
}

const ProjectAppPublishReview = ({
    acknowledgedContentKeys,
    onContentKeyChange,
    reviewFailed,
    reviews,
    unreadSources,
}: ProjectAppPublishReviewProps) => {
    if (reviewFailed) {
        return <p className="text-sm text-content-destructive-primary">The apps could not be checked.</p>;
    }

    if (reviews.length === 0) {
        return null;
    }

    return (
        <fieldset className="min-w-0 space-y-2 border-0 p-0">
            <legend className="text-sm font-medium">Apps</legend>

            <ul aria-label="Apps" className="space-y-2">
                {reviews.map((review) => (
                    <ReviewRow
                        acknowledgedContentKeys={acknowledgedContentKeys}
                        key={
                            [AppPublishReviewState.AgentMissing, AppPublishReviewState.WorkflowMissing].includes(
                                review.state
                            )
                                ? `${review.appId}:${review.state}:${review.contentKey}`
                                : `${review.appId}:${review.state}`
                        }
                        onContentKeyChange={onContentKeyChange}
                        review={review}
                        unreadSources={unreadSources}
                    />
                ))}
            </ul>
        </fieldset>
    );
};

export default ProjectAppPublishReview;
