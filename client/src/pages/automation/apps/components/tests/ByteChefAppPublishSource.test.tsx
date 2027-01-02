import {ByteChefAppPublishSourceType} from '@/pages/automation/apps/hooks/useByteChefAppPublishSources';
import {monacoDiffEditorStub} from '@/shared/util/monaco-test-utils';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ByteChefAppPublishSource from '../ByteChefAppPublishSource';

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => import('@/shared/util/monaco-test-utils'));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({workflowItems: [], workflowLabel: () => 'Billing / Approve'}),
}));

const emptyNeeds = {agents: [], apiCollections: [], connections: [], tables: [], workflows: []};

const tableNeed = {
    columns: [{name: 'title', type: 'STRING'}],
    key: 'requests',
    links: [],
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
        monacoDiffEditorStub.fails = false;
        monacoDiffEditorStub.mounts = true;
    });

    it('compares the accepted source and needs with the published ones', async () => {
        render(<ByteChefAppPublishSource appName="Requests" shown={false} sourceState={toState()} workspaceId="7" />);

        expect(await screen.findByTestId('original-source')).toHaveTextContent('const previous = 1;');
        expect(screen.getByTestId('current-source')).toHaveTextContent('const next = 1;');
        expect(screen.getByText('Compared with project version 2.')).toBeInTheDocument();
        expect(screen.getByText('Changed: operations')).toBeInTheDocument();
        expect(
            within(screen.getByRole('list', {name: 'Now'})).getByText('operations: READ, DELETE')
        ).toBeInTheDocument();
        expect(within(screen.getByRole('list', {name: 'Was'})).getByText('operations: READ')).toBeInTheDocument();
    });

    it('makes hidden characters of the source and of the needs visible', async () => {
        render(
            <ByteChefAppPublishSource
                appName="Requests"
                shown={false}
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
        expect(within(screen.getByRole('list', {name: 'Now'})).getByText('table pay<U+202E>roll')).toBeInTheDocument();
    });

    it('shows a change of one linked column and what the link opens', () => {
        const link = {
            column: 'customer',
            columns: [{name: 'name', type: 'STRING'}],
            labelColumn: 'name',
            tableName: 'customers',
        };

        const linkedTableNeed = {
            ...tableNeed,
            columns: [{name: 'customer', type: 'LINK'}],
            links: [link],
            operations: ['READ', 'CREATE'],
            writableColumns: ['customer'],
        };

        const changedLink = {...link, columns: [...link.columns, {name: 'city', type: 'STRING'}]};

        render(
            <ByteChefAppPublishSource
                appName="Requests"
                shown={false}
                sourceState={toState({
                    acceptedNeeds: {...emptyNeeds, tables: [{...linkedTableNeed, links: [changedLink]}]} as never,
                    publishedNeeds: {...emptyNeeds, tables: [linkedTableNeed]} as never,
                })}
                workspaceId="7"
            />
        );

        expect(screen.getByText('Changed: linked columns')).toBeInTheDocument();
        expect(
            within(screen.getByRole('list', {name: 'Was'})).getByText(
                'link customer: customers (name (STRING)), label: name'
            )
        ).toBeInTheDocument();
        expect(
            within(screen.getByRole('list', {name: 'Now'})).getByText(
                'link customer: customers (name (STRING), city (STRING)), label: name'
            )
        ).toBeInTheDocument();
        expect(
            screen.getByText(
                "Everyone who can use the app can search and see every entry in 'customers' (name, city), to choose one."
            ).parentElement
        ).toHaveClass('text-content-warning-primary');
    });

    it('says that the published source is missing instead of showing an empty difference', async () => {
        render(
            <ByteChefAppPublishSource
                appName="Requests"
                shown={false}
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
                appName="Requests"
                shown={false}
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

    it('allows a confirmation only for a source that was shown', () => {
        const props = {
            appName: 'Requests',
            confirmation: {checked: false, onCheckedChange: vi.fn()},
            sourceState: toState(),
            workspaceId: '7',
        };

        const {rerender} = render(<ByteChefAppPublishSource {...props} shown={false} />);

        expect(getCheckbox()).toBeDisabled();

        rerender(<ByteChefAppPublishSource {...props} shown />);

        expect(getCheckbox()).toBeEnabled();
    });

    it('reports the difference as shown only once it is on the screen, and again for a replaced text', async () => {
        const onShown = vi.fn();
        const props = {appName: 'Requests', onShown, shown: false, workspaceId: '7'};

        monacoDiffEditorStub.mounts = false;

        const {rerender} = render(<ByteChefAppPublishSource {...props} sourceState={toState()} />);

        await screen.findByTestId('current-source');

        expect(onShown).not.toHaveBeenCalled();

        monacoDiffEditorStub.mounts = true;

        rerender(<ByteChefAppPublishSource {...props} sourceState={toState({contentKey: 'app:u5:unread:2'})} />);

        expect(onShown).toHaveBeenCalledTimes(1);

        rerender(<ByteChefAppPublishSource {...props} sourceState={toState({contentKey: 'app:u5:unread:3'})} />);

        expect(onShown).toHaveBeenCalledTimes(2);
    });

    it('says when the source cannot be shown, reports it and keeps the rest', async () => {
        monacoDiffEditorStub.fails = true;

        vi.spyOn(console, 'error').mockImplementation(() => {});

        const onShowFailed = vi.fn();
        const onShown = vi.fn();

        render(
            <ByteChefAppPublishSource
                appName="Requests"
                onShowFailed={onShowFailed}
                onShown={onShown}
                shown={false}
                sourceState={toState()}
                workspaceId="7"
            />
        );

        expect(await screen.findByText('The source could not be shown. Reload the page.')).toBeInTheDocument();
        expect(screen.getByText('Changed: operations')).toBeInTheDocument();
        expect(onShowFailed).toHaveBeenCalledTimes(1);
        expect(onShown).not.toHaveBeenCalled();
    });

    it.each([
        [true, 'This source could not be shown, so it cannot be confirmed. Open it again or reload the page.'],
        [false, 'This source could not be shown, so it cannot be confirmed. Reload the page.'],
    ])('gives the reason why a failed source cannot be confirmed (can be opened again: %s)', (canOpen, reason) => {
        render(
            <ByteChefAppPublishSource
                appName="Requests"
                confirmation={{checked: false, onCheckedChange: vi.fn()}}
                onOpenChange={canOpen ? vi.fn() : undefined}
                open={!canOpen}
                showFailed
                shown={false}
                sourceState={toState()}
                workspaceId="7"
            />
        );

        expect(screen.getByText(reason)).toBeVisible();
        expect(getCheckbox()).toBeDisabled();
        expect(getCheckbox()).toHaveAccessibleDescription(reason);
        expect(screen.queryByText('Not opened yet.')).not.toBeInTheDocument();
    });

    it('mounts no difference while it is closed and says whether it was opened', async () => {
        const onOpenChange = vi.fn();
        const props = {appName: 'Requests', onOpenChange, open: false, sourceState: toState(), workspaceId: '7'};

        const {rerender} = render(<ByteChefAppPublishSource {...props} shown={false} />);

        expect(screen.queryByTestId('current-source')).not.toBeInTheDocument();
        expect(screen.getByText('Not opened yet.')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Show the source of Requests'}));

        expect(onOpenChange).toHaveBeenCalledWith(true);

        rerender(<ByteChefAppPublishSource {...props} shown />);

        expect(screen.queryByText('Not opened yet.')).not.toBeInTheDocument();
    });

    it('announces a text that replaces the shown one across an error', async () => {
        const props = {appName: 'Requests', shown: false, workspaceId: '7'};

        const {rerender} = render(<ByteChefAppPublishSource {...props} sourceState={toState()} />);

        rerender(<ByteChefAppPublishSource {...props} sourceState={{failed: true, retry: vi.fn()}} />);
        rerender(<ByteChefAppPublishSource {...props} sourceState={toState()} />);

        expect(screen.getByRole('status')).toBeEmptyDOMElement();

        rerender(<ByteChefAppPublishSource {...props} sourceState={{failed: true, retry: vi.fn()}} />);
        rerender(<ByteChefAppPublishSource {...props} sourceState={toState({contentKey: 'app:u5:unread:2'})} />);

        expect(screen.getByRole('status')).toHaveTextContent('This source changed while it was shown. Read it again.');
    });

    it('offers no confirmation while the source loads, and Retry when it could not be loaded', async () => {
        const retry = vi.fn();
        const confirmation = {checked: false, onCheckedChange: vi.fn()};

        const {rerender} = render(
            <ByteChefAppPublishSource
                appName="Requests"
                confirmation={confirmation}
                shown={false}
                sourceState={{failed: false, retry}}
                workspaceId="7"
            />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByText('Loading the source.')).toBeInTheDocument();

        rerender(
            <ByteChefAppPublishSource
                appName="Requests"
                confirmation={confirmation}
                shown={false}
                sourceState={{failed: true, retry}}
                workspaceId="7"
            />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(retry).toHaveBeenCalledTimes(1);
    });

    it('announces every text that replaces the shown one', async () => {
        const {rerender} = render(
            <ByteChefAppPublishSource appName="Requests" shown={false} sourceState={toState()} workspaceId="7" />
        );

        await screen.findByTestId('current-source');

        const announcement = screen.getByRole('status');

        expect(announcement).toBeEmptyDOMElement();

        rerender(
            <ByteChefAppPublishSource
                appName="Requests"
                shown={false}
                sourceState={toState({acceptedSource: 'const other = 1;\n', contentKey: 'app:u5:unread:2'})}
                workspaceId="7"
            />
        );

        expect(announcement).toHaveTextContent('This source changed while it was shown. Read it again.');

        rerender(
            <ByteChefAppPublishSource
                appName="Requests"
                shown={false}
                sourceState={toState({publishedProjectVersion: 3})}
                workspaceId="7"
            />
        );

        expect(announcement).toHaveTextContent('This source changed while it was shown (2 times). Read it again.');
    });

    it('asks nothing when somebody has read the source in the meantime', () => {
        render(
            <ByteChefAppPublishSource
                appName="Requests"
                confirmation={{checked: false, onCheckedChange: vi.fn()}}
                shown={false}
                sourceState={toState({contentKey: null})}
                workspaceId="7"
            />
        );

        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(screen.getByText('Somebody has read this source in the meantime.')).toBeInTheDocument();
    });
});
