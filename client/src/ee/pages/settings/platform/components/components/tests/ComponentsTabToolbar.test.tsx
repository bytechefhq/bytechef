import {render, screen, within} from '@/shared/util/test-utils';
import {describe, expect, it} from 'vitest';

import ComponentsTabToolbar, {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '../ComponentsTabToolbar';

const renderToolbar = (count?: number) =>
    render(
        <ComponentsTabToolbarProvider>
            <div data-testid="tab">
                <ComponentsTabCountSlot />
            </div>

            <div data-testid="tab-row">
                <ComponentsTabToolbarSlot />
            </div>

            <div data-testid="tab-content">
                <ComponentsTabToolbar count={count} countLabel="components">
                    <button type="button">Toolbar action</button>
                </ComponentsTabToolbar>
            </div>
        </ComponentsTabToolbarProvider>
    );

describe('ComponentsTabToolbar', () => {
    it('places the count in the tab and the toolbar in the tab row', () => {
        renderToolbar(2);

        expect(within(screen.getByTestId('tab')).getByLabelText('2 components')).toHaveTextContent('2');
        expect(within(screen.getByTestId('tab-row')).getByRole('button', {name: 'Toolbar action'})).toBeInTheDocument();
        expect(screen.getByTestId('tab-content')).toBeEmptyDOMElement();
    });

    it('leaves the count out when it is not known', () => {
        renderToolbar();

        expect(screen.getByTestId('tab')).toHaveTextContent('');
        expect(screen.getByRole('button', {name: 'Toolbar action'})).toBeInTheDocument();
    });
});
