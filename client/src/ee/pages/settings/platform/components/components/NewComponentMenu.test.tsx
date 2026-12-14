import {render, resetAll, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, test, vi} from 'vitest';

import NewComponentMenu from './NewComponentMenu';

const hoisted = vi.hoisted(() => ({
    isTenantAdmin: true,
    mockIsFeatureFlagEnabled: vi.fn(),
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

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => hoisted.mockIsFeatureFlagEnabled,
}));

const renderNewComponentMenu = () =>
    render(
        <MemoryRouter>
            <NewComponentMenu />
        </MemoryRouter>
    );

beforeEach(() => {
    hoisted.isTenantAdmin = true;
    hoisted.mockIsFeatureFlagEnabled.mockReturnValue(false);
});

afterEach(() => {
    resetAll();
});

describe('NewComponentMenu', () => {
    test('offers creating and importing a custom component without the API connectors feature flag', async () => {
        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^custom component$/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import custom component/i})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: /^api connector$/i})).not.toBeInTheDocument();
    });

    test('offers the API connector entries once the API connectors feature flag is on', async () => {
        hoisted.mockIsFeatureFlagEnabled.mockImplementation((flag: string) => flag === 'ff-207');

        const user = userEvent.setup();

        renderNewComponentMenu();

        await user.click(screen.getByRole('button', {name: /new component/i}));

        expect(screen.getByRole('menuitem', {name: /^api connector$/i})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: /import open api file/i})).toBeInTheDocument();
    });

    test('hides the API connector entries from a user who is not a tenant admin', async () => {
        hoisted.isTenantAdmin = false;
        hoisted.mockIsFeatureFlagEnabled.mockImplementation((flag: string) => flag === 'ff-207');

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
