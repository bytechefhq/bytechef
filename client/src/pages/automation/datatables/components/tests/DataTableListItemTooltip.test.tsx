import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, resetAll, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it} from 'vitest';

import DataTableListItemTooltip from '../DataTableListItemTooltip';

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
});

const renderWithTooltipProvider = (lastModifiedDate?: number | null) => {
    return render(
        <TooltipProvider>
            <DataTableListItemTooltip lastModifiedDate={lastModifiedDate} />
        </TooltipProvider>
    );
};

describe('DataTableListItemTooltip', () => {
    it('should render modified text', () => {
        renderWithTooltipProvider(1705000000000);

        expect(screen.getByText(/Modified at/)).toBeInTheDocument();
    });

    it('should display formatted date when lastModifiedDate is provided', () => {
        const timestamp = new Date('2024-01-11T12:00:00').getTime();

        renderWithTooltipProvider(timestamp);

        const formattedDate = new Date(timestamp).toLocaleString();

        expect(screen.getByText(`Modified at ${formattedDate}`)).toBeInTheDocument();
    });

    it('should display No modifications when lastModifiedDate is null', () => {
        renderWithTooltipProvider(null);

        expect(screen.getByText('No modifications')).toBeInTheDocument();
    });

    it('should display No modifications when lastModifiedDate is undefined', () => {
        renderWithTooltipProvider(undefined);

        expect(screen.getByText('No modifications')).toBeInTheDocument();
    });
});
