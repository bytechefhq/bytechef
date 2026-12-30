import {AppPublishReviewState} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ProjectAppPublishReview, {UnreadSourcesI} from '../ProjectAppPublishReview';

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => import('@/shared/util/monaco-test-utils'));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({workflowItems: [], workflowLabel: () => 'Billing / Approve'}),
}));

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

const unreadReview = {
    ...changedReview,
    contentKey: 'app:5f1c:unread:1a2b',
    state: AppPublishReviewState.SourceUnread,
};

const toUnreadSources = (overrides: Partial<UnreadSourcesI> = {}): UnreadSourcesI => ({
    canManage: true,
    confirmedAppIds: [],
    failedAppIds: [],
    onConfirmedChange: vi.fn(),
    onOpenChange: vi.fn(),
    onShowFailed: vi.fn(),
    onShown: vi.fn(),
    openAppId: '5',
    permissionFailed: false,
    permissionPending: false,
    retryPermission: vi.fn(),
    shownAppIds: ['5'],
    sourceStates: new Map([
        [
            '5',
            {
                failed: false,
                publishSource: {
                    acceptedNeeds: {agents: [], apiCollections: [], connections: [], tables: [], workflows: []},
                    acceptedSha256: 'a',
                    acceptedSource: 'const next = 1;',
                    appId: '5',
                    appName: 'Invoice approvals',
                    contentKey: 'app:5f1c:unread:1a2b',
                    publishedNeeds: null,
                    publishedProjectVersion: null,
                    publishedSource: null,
                    publishedSourceMissing: false,
                },
                retry: vi.fn(),
            },
        ],
    ]),
    workspaceId: '7',
    ...overrides,
});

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

    it('shows an unread source and confirms it with its own checkbox', async () => {
        const unreadSources = toUnreadSources();

        render(<ProjectAppPublishReview reviews={[unreadReview]} unreadSources={unreadSources} />);

        expect(screen.getByText('The assistant wrote this source and nobody has read it yet.')).toBeInTheDocument();
        expect(await screen.findByText('const next = 1;')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('checkbox', {name: 'I have read this source'}));

        expect(unreadSources.onConfirmedChange).toHaveBeenCalledWith('5', true);
    });

    it('says who can read the source to someone who cannot manage apps', () => {
        render(
            <ProjectAppPublishReview reviews={[unreadReview]} unreadSources={toUnreadSources({canManage: false})} />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.queryByText('const next = 1;')).not.toBeInTheDocument();
        expect(
            screen.getByText(
                'Only someone who can manage apps in Development can confirm this source. Ask one of them to publish the project.'
            )
        ).toBeInTheDocument();
    });

    it('does not claim a missing right while the rights load or could not be loaded', async () => {
        const retryPermission = vi.fn();

        const {rerender} = render(
            <ProjectAppPublishReview
                reviews={[unreadReview]}
                unreadSources={toUnreadSources({canManage: false, permissionPending: true})}
            />
        );

        expect(screen.queryByText(/Only someone who can manage apps/)).not.toBeInTheDocument();

        rerender(
            <ProjectAppPublishReview
                reviews={[unreadReview]}
                unreadSources={toUnreadSources({canManage: false, permissionFailed: true, retryPermission})}
            />
        );

        expect(screen.queryByText(/Only someone who can manage apps/)).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(retryPermission).toHaveBeenCalledTimes(1);
    });

    it('keeps the rows of one app apart by state and key', async () => {
        const onContentKeyChange = vi.fn();
        const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});

        const missingWorkflowReview = {...changedReview, state: AppPublishReviewState.WorkflowMissing};

        render(
            <ProjectAppPublishReview
                acknowledgedContentKeys={['app:5f1c:workflow:w1:1']}
                onContentKeyChange={onContentKeyChange}
                reviews={[
                    unreadReview,
                    changedReview,
                    {...missingWorkflowReview, contentKey: 'app:5f1c:workflow:w1:1'},
                    {...missingWorkflowReview, contentKey: 'app:5f1c:workflow:w2:1'},
                ]}
                unreadSources={toUnreadSources()}
            />
        );

        const publishAnywayCheckboxes = screen.getAllByRole('checkbox', {name: 'Publish anyway'});

        expect(publishAnywayCheckboxes[0]).toBeChecked();
        expect(publishAnywayCheckboxes[1]).not.toBeChecked();

        await userEvent.click(screen.getAllByText('Publish anyway')[1]);

        expect(onContentKeyChange).toHaveBeenCalledWith('app:5f1c:workflow:w2:1', true);
        expect(consoleError).not.toHaveBeenCalledWith(expect.stringContaining('same key'), expect.anything());

        consoleError.mockRestore();
    });

    it('lets a person publish an app whose agent is missing', async () => {
        const onContentKeyChange = vi.fn();

        render(
            <ProjectAppPublishReview
                acknowledgedContentKeys={[]}
                onContentKeyChange={onContentKeyChange}
                reviews={[
                    {
                        ...changedReview,
                        contentKey: 'app:5f1c:agent:a1:1',
                        state: AppPublishReviewState.AgentMissing,
                    },
                ]}
            />
        );

        expect(screen.getByText('An agent it needs is not in the draft of the project.')).toBeInTheDocument();

        await userEvent.click(screen.getByText('Publish anyway'));

        expect(onContentKeyChange).toHaveBeenCalledWith('app:5f1c:agent:a1:1', true);
    });

    it('says what allowing does when nothing can be ticked', () => {
        render(<ProjectAppPublishReview reviews={[{...changedReview, name: 'Invoice\u202E approvals'}]} />);

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByText('Allowing this publishes it with the last accepted version.')).toBeInTheDocument();
        expect(screen.getByText('Invoice<U+202E> approvals')).toBeInTheDocument();
    });
});
