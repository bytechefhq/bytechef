import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import {AppPublishReviewState, ProjectAppPublishReviewQuery} from '@/shared/middleware/graphql';

type ProjectAppPublishReviewType = ProjectAppPublishReviewQuery['projectAppPublishReview'][number];

const REVIEW_STATE_DESCRIPTIONS: Record<AppPublishReviewState, string> = {
    [AppPublishReviewState.Changed]: 'Its draft changed since it was accepted.',
    [AppPublishReviewState.LeftOut]: 'Left out: its draft was never accepted.',
    [AppPublishReviewState.Published]: 'Published with the project.',
    [AppPublishReviewState.SourceUnread]: 'Nobody has read its accepted source yet.',
    [AppPublishReviewState.WorkflowMissing]: 'A workflow it needs is not in the draft of the project.',
};

const ACKNOWLEDGE_LABELS: Partial<Record<AppPublishReviewState, string>> = {
    [AppPublishReviewState.Changed]: 'Publish with the last accepted version',
    [AppPublishReviewState.WorkflowMissing]: 'Publish anyway',
};

interface ProjectAppPublishReviewProps {
    acknowledgedContentKeys: string[];
    onContentKeyChange: (contentKey: string, checked: boolean) => void;
    reviewFailed?: boolean;
    reviews: ProjectAppPublishReviewType[];
}

const ProjectAppPublishReview = ({
    acknowledgedContentKeys,
    onContentKeyChange,
    reviewFailed,
    reviews,
}: ProjectAppPublishReviewProps) => {
    if (reviewFailed) {
        return <p className="text-sm text-content-destructive-primary">The apps could not be checked.</p>;
    }

    if (reviews.length === 0) {
        return null;
    }

    return (
        <fieldset className="space-y-2 border-0 p-0">
            <legend className="text-sm font-medium">Apps</legend>

            <ul aria-label="Apps" className="space-y-2">
                {reviews.map((review) => {
                    const acknowledgeLabel = review.contentKey ? ACKNOWLEDGE_LABELS[review.state] : undefined;

                    const checkboxId = `app-publish-review-${review.appId}`;

                    return (
                        <li
                            className="rounded-md border border-stroke-neutral-secondary p-2 text-sm"
                            key={review.appId}
                        >
                            <p className="font-medium">{review.name}</p>

                            <p className="text-content-neutral-secondary">
                                {review.details || REVIEW_STATE_DESCRIPTIONS[review.state]}
                            </p>

                            {review.needsAcceptedAfterSource && (
                                <p className="text-content-warning-primary">
                                    Its needs were accepted after its source, so the last accepted version may not fit
                                    together.
                                </p>
                            )}

                            {acknowledgeLabel && review.contentKey && (
                                <div className="mt-2 flex items-center gap-2">
                                    <Checkbox
                                        checked={acknowledgedContentKeys.includes(review.contentKey)}
                                        id={checkboxId}
                                        onCheckedChange={(checked) =>
                                            onContentKeyChange(review.contentKey!, checked === true)
                                        }
                                    />

                                    <Label className="font-normal" htmlFor={checkboxId}>
                                        {acknowledgeLabel}
                                    </Label>
                                </div>
                            )}
                        </li>
                    );
                })}
            </ul>
        </fieldset>
    );
};

export default ProjectAppPublishReview;
