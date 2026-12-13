import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {CustomComponentLanguage, CustomComponentStatus} from '@/shared/middleware/graphql';
import {render, resetAll, screen, within} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, test, vi} from 'vitest';

import CustomComponents2 from '../CustomComponents2';

const hoisted = vi.hoisted(() => ({
    mockUseCustomComponentsQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useCreateCustomComponentMutation: () => ({isPending: false, mutate: vi.fn()}),
        useCustomComponentDefinitionQuery: () => ({data: undefined, isError: false, isLoading: false}),
        useCustomComponentsQuery: hoisted.mockUseCustomComponentsQuery,
        useDeleteCustomComponentMutation: () => ({mutate: vi.fn()}),
        useEnableCustomComponentMutation: () => ({mutate: vi.fn()}),
    };
});

const createCustomComponent = (id: string, title: string, enabled: boolean, lastModifiedDate: string) => ({
    componentVersion: 1,
    createdBy: null,
    createdDate: null,
    description: null,
    enabled,
    icon: null,
    id,
    language: CustomComponentLanguage.Javascript,
    lastModifiedBy: null,
    lastModifiedDate,
    name: title.toLowerCase().replace(' ', '-'),
    publishedDate: null,
    status: CustomComponentStatus.Draft,
    title,
    version: 1,
});

const renderCustomComponents = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <CustomComponents2 />
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowTitles = () =>
    within(screen.getByRole('list', {name: 'Custom components'}))
        .getAllByRole('listitem')
        .map((row) => within(row).getByRole('link').textContent);

beforeEach(() => {
    hoisted.mockUseCustomComponentsQuery.mockReturnValue({
        data: {customComponents: []},
        error: null,
        isLoading: false,
    });
});

afterEach(() => {
    resetAll();
});

describe('CustomComponents2', () => {
    test('offers creating and importing a component from one New Component menu', async () => {
        const user = userEvent.setup();

        renderCustomComponents();

        expect(screen.getByText('No Custom Components')).toBeInTheDocument();
        expect(screen.getAllByRole('button', {name: /new component/i})).toHaveLength(1);

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /new component/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import component/i})).toBeInTheDocument();
    });

    test('opens the create dialog from the New Component menu item', async () => {
        const user = userEvent.setup();

        renderCustomComponents();

        await user.click(screen.getByRole('button', {name: /new component/i}));
        await user.click(screen.getByRole('menuitem', {name: /new component/i}));

        expect(await screen.findByRole('dialog', {name: /new custom component/i})).toBeInTheDocument();
    });

    test('shows a loading skeleton while the components load', () => {
        hoisted.mockUseCustomComponentsQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderCustomComponents();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading custom components')).toBeInTheDocument();
    });

    test('lists components sorted by name with a count, and searches them', async () => {
        hoisted.mockUseCustomComponentsQuery.mockReturnValue({
            data: {
                customComponents: [
                    createCustomComponent('1', 'Zendesk Sync', true, '2026-01-02T10:00:00Z'),
                    createCustomComponent('2', 'Acme Tickets', false, '2026-03-02T10:00:00Z'),
                ],
            },
            error: null,
            isLoading: false,
        });

        const user = userEvent.setup();

        renderCustomComponents();

        expect(screen.getByLabelText('2 custom components')).toBeInTheDocument();
        expect(getRowTitles()).toEqual(['Acme Tickets', 'Zendesk Sync']);
        expect(screen.getByRole('button', {name: 'More actions for Acme Tickets'})).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: /^modified: sort/i}));

        expect(getRowTitles()).toEqual(['Acme Tickets', 'Zendesk Sync']);

        await user.click(screen.getByRole('button', {name: /^modified: sort/i}));

        expect(getRowTitles()).toEqual(['Zendesk Sync', 'Acme Tickets']);

        await user.type(screen.getByRole('searchbox', {name: 'Search custom components'}), 'zendesk');

        expect(getRowTitles()).toEqual(['Zendesk Sync']);

        await user.clear(screen.getByRole('searchbox', {name: 'Search custom components'}));
        await user.type(screen.getByRole('searchbox', {name: 'Search custom components'}), 'nothing');

        expect(screen.getByText('No custom components match “nothing”.')).toBeInTheDocument();
    });
});
