import {render, resetAll, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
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

beforeEach(() => {
    hoisted.isTenantAdmin = true;
});

afterEach(() => {
    resetAll();
});

describe('NewComponentMenu', () => {
    test('offers creating and importing a custom component', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^custom component$/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import custom component/i})).toBeInTheDocument();
    });

    test('offers an admin the API connector entries', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^api connector$/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import open api file/i})).toBeInTheDocument();
    });

    test('hides the API connector entries from a user who is not a tenant admin', async () => {
        hoisted.isTenantAdmin = false;
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^custom component$/i})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: /^api connector$/i})).not.toBeInTheDocument();
    });

    test('opens the create dialog from the Custom Component menu item', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));
        await user.click(screen.getByRole('menuitem', {name: /^custom component$/i}));

        expect(await screen.findByRole('dialog', {name: /new custom component/i})).toBeInTheDocument();
    });

    test('opens the import dialog from the Import Custom Component menu item', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));
        await user.click(screen.getByRole('menuitem', {name: /import custom component/i}));

        expect(await screen.findByRole('dialog', {name: /import custom component/i})).toBeInTheDocument();
    });
});
