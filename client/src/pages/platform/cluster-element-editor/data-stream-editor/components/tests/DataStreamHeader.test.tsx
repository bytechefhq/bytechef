import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import DataStreamHeader from '../DataStreamHeader';

describe('DataStreamHeader', () => {
    it('marks the Data Stream editor as beta next to its title', () => {
        render(<DataStreamHeader />);

        expect(screen.getByText('Data Stream Editor')).toBeInTheDocument();
        expect(screen.getByText('Beta')).toBeInTheDocument();
    });
});
