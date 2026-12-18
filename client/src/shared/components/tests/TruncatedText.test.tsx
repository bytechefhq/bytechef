import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {afterEach, describe, expect, it, vi} from 'vitest';

import TruncatedText from '../TruncatedText';

const SUMMARY = '2 workflows · 1 agent · 1 data sync · 3 deployments';

const renderText = (scrollWidth: number) => {
    vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(100);
    vi.spyOn(Element.prototype, 'scrollWidth', 'get').mockReturnValue(scrollWidth);

    render(
        <TooltipProvider delayDuration={0}>
            <TruncatedText text={SUMMARY} />
        </TooltipProvider>
    );
};

afterEach(() => {
    vi.restoreAllMocks();
});

describe('TruncatedText', () => {
    it('shows the whole text in a tooltip when it is cut off', async () => {
        renderText(250);

        await userEvent.hover(screen.getByText(SUMMARY));

        expect(await screen.findByRole('tooltip')).toHaveTextContent(SUMMARY);
    });

    it('shows no tooltip when the text fits', async () => {
        renderText(100);

        await userEvent.hover(screen.getByText(SUMMARY));

        expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    });
});
