import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {CustomComponent, CustomComponentLanguage, CustomComponentStatus} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import CustomComponentRow2 from '../components/CustomComponentRow2';

const hoisted = vi.hoisted(() => ({
    mockDeleteMutate: vi.fn(),
    mockEnableMutate: vi.fn(),
    mockIsAdmin: vi.fn(),
    mockNavigate: vi.fn(),
    mockUseCustomComponentDefinitionQuery: vi.fn(),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.mockIsAdmin()}));

vi.mock('react-router-dom', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('react-router-dom');

    return {
        ...actual,
        useNavigate: () => hoisted.mockNavigate,
    };
});

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useCustomComponentDefinitionQuery: hoisted.mockUseCustomComponentDefinitionQuery,
        useDeleteCustomComponentMutation: () => ({mutate: hoisted.mockDeleteMutate}),
        useEnableCustomComponentMutation: () => ({mutate: hoisted.mockEnableMutate}),
    };
});

const createCustomComponent = (
    language: CustomComponentLanguage,
    status: CustomComponentStatus = CustomComponentStatus.Draft
): CustomComponent => ({
    componentVersion: 1,
    createdBy: null,
    createdDate: null,
    description: null,
    enabled: true,
    icon: null,
    id: '1',
    language,
    lastModifiedBy: null,
    lastModifiedDate: '2026-03-04T10:00:00Z',
    name: 'my-component',
    status,
    title: 'My Component',
    version: 1,
});

const renderRow = (customComponent: CustomComponent) =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={['/settings/components/custom']}>
                <Routes>
                    <Route
                        element={
                            <ul>
                                <CustomComponentRow2 customComponent={customComponent} />
                            </ul>
                        }
                        path="*"
                    />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

beforeEach(() => {
    hoisted.mockIsAdmin.mockReturnValue(true);
    hoisted.mockUseCustomComponentDefinitionQuery.mockReturnValue({data: undefined, isError: false, isLoading: false});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('CustomComponentRow2', () => {
    it('does not offer or load the actions and triggers for a user who is not an admin', async () => {
        hoisted.mockIsAdmin.mockReturnValue(false);

        renderRow(createCustomComponent(CustomComponentLanguage.Java));

        await userEvent.click(screen.getByText('my-component'));

        expect(screen.queryByRole('button', {name: 'Show actions and triggers'})).not.toBeInTheDocument();
        expect(screen.queryByRole('tab')).not.toBeInTheDocument();
    });

    it('links the title of a non-Java component to the existing detail page', () => {
        renderRow(createCustomComponent(CustomComponentLanguage.Javascript));

        expect(screen.getByRole('link', {name: 'My Component'})).toHaveAttribute(
            'href',
            '/settings/components/custom/1'
        );
        expect(screen.getByText('my-component')).toBeInTheDocument();
    });

    it('navigates to the detail page when a non-Java row is clicked', async () => {
        renderRow(createCustomComponent(CustomComponentLanguage.Javascript));

        await userEvent.click(screen.getByText('my-component'));

        expect(hoisted.mockNavigate).toHaveBeenCalledWith('/settings/components/custom/1');
    });

    it('expands a Java component on row click instead of navigating', async () => {
        hoisted.mockUseCustomComponentDefinitionQuery.mockReturnValue({
            data: {
                customComponentDefinition: {
                    actions: [{description: null, name: 'doSomething', title: 'Do Something'}],
                    triggers: [],
                },
            },
            isError: false,
            isLoading: false,
        });

        renderRow(createCustomComponent(CustomComponentLanguage.Java));

        expect(screen.queryByRole('link')).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('my-component'));

        expect(hoisted.mockNavigate).not.toHaveBeenCalled();
        expect(await screen.findByText('Do Something')).toBeInTheDocument();
    });

    it('loads no definition until the row is expanded, then shows actions and triggers in tabs', async () => {
        hoisted.mockUseCustomComponentDefinitionQuery.mockReturnValue({
            data: {
                customComponentDefinition: {
                    actions: [{description: 'Fetches a ticket', name: 'getTicket', title: 'Get Ticket'}],
                    triggers: [{description: null, name: 'newTicket', title: 'New Ticket'}],
                },
            },
            isError: false,
            isLoading: false,
        });

        renderRow(createCustomComponent(CustomComponentLanguage.Javascript));

        expect(hoisted.mockUseCustomComponentDefinitionQuery).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Show actions and triggers'}));

        expect(hoisted.mockNavigate).not.toHaveBeenCalled();
        expect(hoisted.mockUseCustomComponentDefinitionQuery).toHaveBeenLastCalledWith({id: '1'});
        expect(screen.getByRole('tab', {name: 'Actions (1)'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('Get Ticket')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Triggers (1)'}));

        expect(screen.getByText('New Ticket')).toBeInTheDocument();
        expect(hoisted.mockNavigate).not.toHaveBeenCalled();
    });

    it('tells the user to fix the source when a JavaScript component definition cannot be loaded', async () => {
        hoisted.mockUseCustomComponentDefinitionQuery.mockReturnValue({
            data: undefined,
            isError: true,
            isLoading: false,
        });

        renderRow(createCustomComponent(CustomComponentLanguage.Javascript));

        await userEvent.click(screen.getByRole('button', {name: 'Show actions and triggers'}));

        expect(
            screen.getByText('The component definition could not be loaded. Open the component to fix its source.')
        ).toBeInTheDocument();
        expect(screen.queryByRole('tab')).not.toBeInTheDocument();
    });

    it('renders the language, version and status badges and the modified date', () => {
        renderRow(createCustomComponent(CustomComponentLanguage.Java, CustomComponentStatus.Published));

        expect(screen.getByText('Java')).toBeInTheDocument();
        expect(screen.getByText('V1')).toBeInTheDocument();
        expect(screen.getByText('PUBLISHED')).toBeInTheDocument();
        expect(screen.queryByText('DRAFT')).not.toBeInTheDocument();
        expect(screen.getByText('Mar 4, 2026')).toBeInTheDocument();
    });

    it('toggles the component without navigating', async () => {
        renderRow(createCustomComponent(CustomComponentLanguage.Javascript));

        await userEvent.click(screen.getByRole('switch', {name: 'Enable My Component'}));

        expect(hoisted.mockEnableMutate).toHaveBeenCalledWith({enable: false, id: '1'});
        expect(hoisted.mockNavigate).not.toHaveBeenCalled();
    });

    it('deletes the component from the row menu after confirmation', async () => {
        renderRow(createCustomComponent(CustomComponentLanguage.Javascript));

        await userEvent.click(screen.getByRole('button', {name: 'More actions for My Component'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(hoisted.mockNavigate).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(hoisted.mockDeleteMutate).toHaveBeenCalledWith({id: '1'});
    });
});
