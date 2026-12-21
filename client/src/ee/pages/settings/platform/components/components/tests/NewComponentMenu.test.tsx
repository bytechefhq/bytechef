import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, test, vi} from 'vitest';

import NewComponentMenu from '../NewComponentMenu';

const hoisted = vi.hoisted(() => ({
    isTenantAdmin: true,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useCreateCustomComponentMutation: () => ({isPending: false, mutate: vi.fn()}),
    };
});

const renderNewComponentMenu = () =>
    render(
        <MemoryRouter>
            <NewComponentMenu />
        </MemoryRouter>
    );

const setCopilotEnabled = (enabled: boolean) => {
    applicationInfoStore.setState((state) => ({
        ai: {...state.ai, copilot: {...state.ai.copilot, enabled}},
    }));
};

beforeEach(() => {
    hoisted.isTenantAdmin = true;

    setCopilotEnabled(false);
});

afterEach(() => {
    resetAll();
});

describe('NewComponentMenu', () => {
    test('offers creating and importing a custom component', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^custom component beta$/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import custom component/i})).toBeInTheDocument();
    });

    test('offers an admin the API connector entries', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^api connector beta$/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import open api file/i})).toBeInTheDocument();
    });

    test('hides the API connector entries from a user who is not a tenant admin', async () => {
        hoisted.isTenantAdmin = false;
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^custom component beta$/i})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: /^api connector beta$/i})).not.toBeInTheDocument();
    });

    test('opens the create dialog from the Custom Component menu item', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));
        await user.click(screen.getByRole('menuitem', {name: /^custom component beta$/i}));

        expect(await screen.findByRole('dialog', {name: /new custom component/i})).toBeInTheDocument();
    });

    test('opens the import dialog from the Import Custom Component menu item', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));
        await user.click(screen.getByRole('menuitem', {name: /import custom component/i}));

        expect(await screen.findByRole('dialog', {name: /import custom component/i})).toBeInTheDocument();
    });

    test('opens the AI composer from the Custom Component With AI menu item', async () => {
        setCopilotEnabled(true);

        const user = userEvent.setup();

        render(
            <MemoryRouter initialEntries={['/']}>
                <Routes>
                    <Route element={<NewComponentMenu />} path="/" />

                    <Route element={<div data-testid="composer" />} path="/settings/components/custom/new" />
                </Routes>
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: /new component/i}));
        await user.click(screen.getByRole('menuitem', {name: /custom component with ai/i}));

        expect(screen.getByTestId('composer')).toBeInTheDocument();
    });

    test.each([
        ['Copilot is disabled', false, true],
        ['the user is not a tenant admin', true, false],
    ])('hides Custom Component With AI when %s', async (_reason, copilotEnabled, isTenantAdmin) => {
        setCopilotEnabled(copilotEnabled);
        hoisted.isTenantAdmin = isTenantAdmin;

        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.queryByRole('menuitem', {name: /custom component with ai/i})).not.toBeInTheDocument();
    });
});
