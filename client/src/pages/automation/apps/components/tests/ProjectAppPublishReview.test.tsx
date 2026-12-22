import {AppPublishReviewState} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ProjectAppPublishReview from '../ProjectAppPublishReview';

const changedReview = {
    appId: '5',
    contentKey: 'app:5f1c:outdated:9a8b',
    details: null,
    name: 'Invoice approvals',
    needsAcceptedAfterSource: false,
    needsSha256: null,
    sourceSha256: null,
    state: AppPublishReviewState.Changed,
};

const MISMATCH_WARNING = 'Its needs were accepted after its source, so the last accepted version may not fit together.';

const renderReview = (needsAcceptedAfterSource: boolean, onContentKeyChange = vi.fn()) =>
    render(
        <ProjectAppPublishReview
            acknowledgedContentKeys={[]}
            onContentKeyChange={onContentKeyChange}
            reviews={[{...changedReview, needsAcceptedAfterSource}]}
        />
    );

describe('ProjectAppPublishReview', () => {
    it('warns when the needs were accepted after the source', () => {
        renderReview(true);

        expect(screen.getByText(MISMATCH_WARNING)).toBeInTheDocument();
    });

    it('does not warn when the last accepted version fits together', () => {
        renderReview(false);

        expect(screen.queryByText(MISMATCH_WARNING)).not.toBeInTheDocument();
    });

    it('acknowledges with the content key of the review', async () => {
        const onContentKeyChange = vi.fn();

        renderReview(false, onContentKeyChange);

        await userEvent.click(screen.getByRole('checkbox', {name: 'Publish with the last accepted version'}));

        expect(onContentKeyChange).toHaveBeenCalledWith('app:5f1c:outdated:9a8b', true);
    });
});
