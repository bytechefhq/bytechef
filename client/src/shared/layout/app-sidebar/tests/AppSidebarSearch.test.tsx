import {SidebarProvider, useSidebar} from '@/components/ui/sidebar';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {AppSidebarSearch} from '../AppSidebarSearch';

const hoisted = vi.hoisted(() => ({isMac: true, isMobile: false}));

vi.mock('@/shared/hooks/useIsMobile', () => ({
    useIsMobile: () => hoisted.isMobile,
}));

vi.mock('@/shared/command-bar/shortcuts', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/command-bar/shortcuts')>()),
    isMacPlatform: () => hoisted.isMac,
}));

const SheetState = () => {
    const {openMobile, setOpenMobile} = useSidebar();

    return (
        <>
            <button onClick={() => setOpenMobile(true)} type="button">
                Open sheet
            </button>

            <div data-testid="sheet-state">{openMobile ? 'open' : 'closed'}</div>
        </>
    );
};

const renderSearch = (defaultOpen = true) =>
    render(
        <SidebarProvider defaultOpen={defaultOpen}>
            <AppSidebarSearch />

            <SheetState />
        </SidebarProvider>
    );

describe('AppSidebarSearch', () => {
    beforeEach(() => {
        hoisted.isMac = true;
        hoisted.isMobile = false;

        featureFlagsStore.getState().setFeatureFlag('ff-2396', true);

        useCommandBarStore.setState({open: false, query: '', stack: []});
    });

    it('renders nothing while the feature flag is off', () => {
        featureFlagsStore.getState().setFeatureFlag('ff-2396', false);

        renderSearch();

        expect(screen.queryByRole('button', {name: 'Search Preview'})).not.toBeInTheDocument();
    });

    describe('expanded', () => {
        it('shows the label, the Preview badge and the shortcut', () => {
            renderSearch();

            const button = screen.getByRole('button', {name: 'Search Preview'});

            expect(button).toHaveTextContent('Search');
            expect(button).toHaveTextContent('Preview');
            expect(button).toHaveTextContent('⌘ K');
        });

        it('opens the command bar on click', async () => {
            renderSearch();

            await userEvent.click(screen.getByRole('button', {name: 'Search Preview'}));

            expect(useCommandBarStore.getState().open).toBe(true);
        });

        it('announces the shortcut and the dialog on macOS', () => {
            renderSearch();

            const button = screen.getByRole('button', {name: 'Search Preview'});

            expect(button).toHaveAttribute('aria-keyshortcuts', 'Meta+K');
            expect(button).toHaveAttribute('aria-haspopup', 'dialog');
            expect(screen.getByText('⌘ K')).toHaveAttribute('aria-hidden', 'true');
        });

        it('shows Ctrl+K and announces Control+K outside macOS', () => {
            hoisted.isMac = false;

            renderSearch();

            const button = screen.getByRole('button', {name: 'Search Preview'});

            expect(button).toHaveAttribute('aria-keyshortcuts', 'Control+K');
            expect(button).toHaveTextContent('Ctrl+K');
        });
    });

    describe('minimized', () => {
        it('keeps the button and its name, without the visible label', () => {
            renderSearch(false);

            const button = screen.getByRole('button', {name: 'Search Preview'});

            expect(button).toBeInTheDocument();
            expect(button.textContent).toBe('');
        });

        it('opens the command bar on click', async () => {
            renderSearch(false);

            await userEvent.click(screen.getByRole('button', {name: 'Search Preview'}));

            expect(useCommandBarStore.getState().open).toBe(true);
        });

        it('shows the label, the Preview badge and the shortcut in the tooltip', async () => {
            renderSearch(false);

            await userEvent.hover(screen.getByRole('button', {name: 'Search Preview'}));

            const tooltip = await screen.findByRole('tooltip');

            expect(tooltip).toHaveTextContent('Search');
            expect(tooltip).toHaveTextContent('Preview');
            expect(tooltip).toHaveTextContent('⌘ K');
        });
    });

    describe('mobile', () => {
        it('closes the sheet and opens the command bar on click', async () => {
            hoisted.isMobile = true;

            renderSearch();

            await userEvent.click(screen.getByRole('button', {name: 'Open sheet'}));

            expect(screen.getByTestId('sheet-state')).toHaveTextContent('open');

            await userEvent.click(screen.getByRole('button', {name: 'Search Preview'}));

            expect(screen.getByTestId('sheet-state')).toHaveTextContent('closed');
            expect(useCommandBarStore.getState().open).toBe(true);
        });
    });
});
