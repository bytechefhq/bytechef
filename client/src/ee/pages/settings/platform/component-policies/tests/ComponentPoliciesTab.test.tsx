import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import ComponentPoliciesTab from '../ComponentPoliciesTab';

vi.mock('../components/ComponentVisibilityTab', () => ({
    default: () => <div>Component visibility tab</div>,
}));

describe('ComponentPoliciesTab', () => {
    it('renders the Component Visibility tab with its content', () => {
        render(<ComponentPoliciesTab />);

        expect(screen.getByRole('tab', {name: 'Component Visibility'})).toBeInTheDocument();
        expect(screen.getByText('Component visibility tab')).toBeInTheDocument();
    });
});
