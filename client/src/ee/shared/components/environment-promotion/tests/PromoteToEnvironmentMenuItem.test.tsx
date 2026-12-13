import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import PromoteToEnvironmentMenuItem from '../PromoteToEnvironmentMenuItem';

const hoisted = vi.hoisted(() => ({
    edition: 'EE' as string | undefined,
    environments: [] as {id: string; name: string}[],
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({application: hoisted.edition === undefined ? undefined : {edition: hoisted.edition}}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useEnvironmentsQuery: () => ({data: {environments: hoisted.environments}}),
    };
});

vi.mock('@/components/DropdownMenu/DropdownMenu', () => ({
    DropdownMenuItem: ({
        'aria-label': ariaLabel,
        children,
        className,
        disabled,
        onClick,
    }: {
        'aria-label'?: string;
        children?: React.ReactNode;
        className?: string;
        disabled?: boolean;
        onClick?: () => void;
    }) => (
        <button aria-label={ariaLabel} className={className} disabled={disabled} onClick={onClick} type="button">
            {children}
        </button>
    ),
}));

const TWO_ENVIRONMENTS = [
    {id: '0', name: 'Development'},
    {id: '1', name: 'Staging'},
];

describe('PromoteToEnvironmentMenuItem', () => {
    beforeEach(() => {
        hoisted.edition = 'EE';
        hoisted.environments = TWO_ENVIRONMENTS;
    });

    it('renders an enabled item with the Beta badge on EE with two or more environments', async () => {
        const onClick = vi.fn();
        const user = userEvent.setup();

        render(<PromoteToEnvironmentMenuItem className="dropdown-menu-item" onClick={onClick} />);

        const promoteMenuItem = screen.getByRole('button', {name: /^Promote to environment/});

        expect(promoteMenuItem).toBeEnabled();
        expect(promoteMenuItem).toHaveClass('dropdown-menu-item');
        expect(promoteMenuItem).toHaveTextContent('Beta');
        expect(promoteMenuItem).not.toHaveTextContent('EE');

        await user.click(promoteMenuItem);

        expect(onClick).toHaveBeenCalledTimes(1);
    });

    it('renders nothing on EE with a single environment', () => {
        hoisted.environments = [{id: '0', name: 'Development'}];

        render(<PromoteToEnvironmentMenuItem onClick={vi.fn()} />);

        expect(screen.queryByText('Promote to environment…')).not.toBeInTheDocument();
    });

    it('renders a disabled item with the Beta and EE badges on CE', async () => {
        hoisted.edition = 'CE';
        hoisted.environments = [{id: '0', name: 'Development'}];

        const onClick = vi.fn();
        const user = userEvent.setup();

        render(<PromoteToEnvironmentMenuItem onClick={onClick} />);

        const promoteMenuItem = screen.getByRole('button', {
            name: 'Promote to environment, Enterprise Edition only',
        });

        expect(promoteMenuItem).toBeDisabled();
        expect(promoteMenuItem).toHaveTextContent('Beta');
        expect(promoteMenuItem).toHaveTextContent('EE');

        await user.click(promoteMenuItem);

        expect(onClick).not.toHaveBeenCalled();
    });

    it('renders nothing while the application info has not loaded', () => {
        hoisted.edition = undefined;

        render(<PromoteToEnvironmentMenuItem onClick={vi.fn()} />);

        expect(screen.queryByText('Promote to environment…')).not.toBeInTheDocument();
    });
});
