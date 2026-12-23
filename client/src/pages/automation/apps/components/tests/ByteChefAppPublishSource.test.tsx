import {ByteChefAppPublishSourceType} from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import {monacoDiffEditorStub} from '@/shared/util/monaco-test-utils';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ByteChefAppPublishSource from '../ByteChefAppPublishSource';

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => import('@/shared/util/monaco-test-utils'));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({workflowItems: [], workflowLabel: () => 'Billing / Approve'}),
}));

const emptyNeeds = {apiCollections: [], connections: [], tables: [], workflows: []};

const tableNeed = {
    columns: [{name: 'title', type: 'STRING'}],
    key: 'requests',
    operations: ['READ'],
    ownerColumn: null,
    serverSetValues: [],
    tableName: 'requests',
    writableColumns: [],
};

const publishSource = {
    acceptedNeeds: {...emptyNeeds, tables: [{...tableNeed, operations: ['READ', 'DELETE']}]},
    acceptedSha256: 'a'.repeat(64),
    acceptedSource: 'const next = 1;\n',
    appId: '5',
    appName: 'Requests',
    contentKey: 'app:u5:unread:1',
    publishedNeeds: {...emptyNeeds, tables: [tableNeed]},
    publishedProjectVersion: 2,
    publishedSource: 'const previous = 1;\n',
    publishedSourceMissing: false,
} as ByteChefAppPublishSourceType;

const toState = (overrides: Partial<ByteChefAppPublishSourceType> = {}) => ({
    failed: false,
    publishSource: {...publishSource, ...overrides},
    retry: vi.fn(),
});

const getCheckbox = () => screen.getByRole('checkbox', {name: 'I have read this source'});

describe('ByteChefAppPublishSource', () => {
    beforeEach(() => {
        monacoDiffEditorStub.mounts = true;
    });

    it('compares the accepted source and needs with the published ones', async () => {
        render(<ByteChefAppPublishSource sourceState={toState()} workspaceId="7" />);

        expect(await screen.findByTestId('original-source')).toHaveTextContent('const previous = 1;');
        expect(screen.getByTestId('current-source')).toHaveTextContent('const next = 1;');
        expect(screen.getByText('Compared with project version 2.')).toBeInTheDocument();
        expect(screen.getByText('Changed: operations')).toBeInTheDocument();
        expect(screen.getByText(/^Now: .*DELETE/)).toBeInTheDocument();
    });

    it('makes hidden characters of the source and of the needs visible', async () => {
        render(
            <ByteChefAppPublishSource
                sourceState={toState({
                    acceptedNeeds: {
                        ...emptyNeeds,
                        tables: [{...tableNeed, tableName: 'pay\u202Eroll'}],
                    } as never,
                    acceptedSource: 'const a\u200B = 1;\n',
                })}
                workspaceId="7"
            />
        );

        expect(await screen.findByTestId('current-source')).toHaveTextContent('const a<U+200B> = 1;');
        expect(screen.getByText(/The file has 1 character shown as/)).toBeInTheDocument();
        expect(screen.getByText(/^Now: table pay<U\+202E>roll/)).toBeInTheDocument();
    });

    it('says that the published source is missing instead of showing an empty difference', async () => {
        render(
            <ByteChefAppPublishSource
                sourceState={toState({publishedSource: null, publishedSourceMissing: true})}
                workspaceId="7"
            />
        );

        expect(
            screen.getByText(
                'The source of project version 2 is no longer stored, so there is nothing to compare with. All of the accepted source is shown as new.'
            )
        ).toBeInTheDocument();
        expect(await screen.findByTestId('original-source')).toBeEmptyDOMElement();
    });

    it('says when the app was never published', () => {
        render(
            <ByteChefAppPublishSource
                sourceState={toState({
                    publishedNeeds: null,
                    publishedProjectVersion: null,
                    publishedSource: null,
                })}
                workspaceId="7"
            />
        );

        expect(screen.getByText('The app was never published, so all of it is new.')).toBeInTheDocument();
        expect(screen.getByText('Added')).toBeInTheDocument();
    });

    it('allows no confirmation before the difference is on the screen', async () => {
        monacoDiffEditorStub.mounts = false;

        render(
            <ByteChefAppPublishSource
                confirmation={{checked: false, onCheckedChange: vi.fn()}}
                sourceState={toState()}
                workspaceId="7"
            />
        );

        await screen.findByTestId('current-source');

        expect(getCheckbox()).toBeDisabled();
    });

    it('offers no confirmation while the source loads, and Retry when it could not be loaded', async () => {
        const retry = vi.fn();
        const confirmation = {checked: false, onCheckedChange: vi.fn()};

        const {rerender} = render(
            <ByteChefAppPublishSource
                confirmation={confirmation}
                sourceState={{failed: false, retry}}
                workspaceId="7"
            />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByText('Loading the source.')).toBeInTheDocument();

        rerender(
            <ByteChefAppPublishSource confirmation={confirmation} sourceState={{failed: true, retry}} workspaceId="7" />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(retry).toHaveBeenCalledTimes(1);
    });

    it('announces every text that replaces the shown one', async () => {
        const {rerender} = render(<ByteChefAppPublishSource sourceState={toState()} workspaceId="7" />);

        await screen.findByTestId('current-source');

        const announcement = screen.getByRole('status');

        expect(announcement).toBeEmptyDOMElement();

        rerender(
            <ByteChefAppPublishSource
                sourceState={toState({acceptedSource: 'const other = 1;\n', contentKey: 'app:u5:unread:2'})}
                workspaceId="7"
            />
        );

        expect(announcement).toHaveTextContent('This source changed while it was shown. Read it again.');

        rerender(<ByteChefAppPublishSource sourceState={toState({publishedProjectVersion: 3})} workspaceId="7" />);

        expect(announcement).toHaveTextContent('This source changed while it was shown (2 times). Read it again.');
    });

    it('asks nothing when somebody has read the source in the meantime', () => {
        render(
            <ByteChefAppPublishSource
                confirmation={{checked: false, onCheckedChange: vi.fn()}}
                sourceState={toState({contentKey: null})}
                workspaceId="7"
            />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByText('Somebody has read this source in the meantime.')).toBeInTheDocument();
    });
});
