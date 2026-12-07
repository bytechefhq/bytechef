import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it} from 'vitest';

import CopilotBetaTag from './CopilotBetaTag';

describe('CopilotBetaTag', () => {
    it('should render a Beta badge hidden from assistive technology', () => {
        render(<CopilotBetaTag />);

        const tag = screen.getByText('Beta').parentElement;

        expect(tag).toHaveAttribute('aria-hidden', 'true');
        expect(tag).toHaveClass('absolute');
    });

    it('should merge a custom class name into the corner position', () => {
        render(<CopilotBetaTag className="-top-2" />);

        const tag = screen.getByText('Beta').parentElement;

        expect(tag).toHaveClass('-top-2');
        expect(tag).not.toHaveClass('-top-1');
    });
});
