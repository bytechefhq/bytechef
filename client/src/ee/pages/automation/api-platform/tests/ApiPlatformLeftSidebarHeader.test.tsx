import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import ApiPlatformLeftSidebarHeader from '../ApiPlatformLeftSidebarHeader';

describe('ApiPlatformLeftSidebarHeader', () => {
    it('marks the API Platform as beta next to its title', () => {
        render(<ApiPlatformLeftSidebarHeader />);

        expect(screen.getByText('API Collections')).toBeInTheDocument();
        expect(screen.getByText('Beta')).toBeInTheDocument();
    });
});
