import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import ComponentPolicies from './ComponentPolicies';

vi.mock('@/ee/pages/settings/platform/component-policies/components/ComponentVisibilityTab', () => ({
    default: () => <div>Component visibility tab</div>,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, header}: {children: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            {children}
        </div>
    ),
}));

vi.mock('@/shared/layout/Header', () => ({
    default: ({title}: {title: string}) => <h1>{title}</h1>,
}));

describe('ComponentPolicies', () => {
    it('renders the Component Policies header and the visibility tab', () => {
        render(<ComponentPolicies />);

        expect(screen.getByRole('heading', {name: 'Component Policies'})).toBeInTheDocument();
        expect(screen.getByText('Component visibility tab')).toBeInTheDocument();
    });
});
