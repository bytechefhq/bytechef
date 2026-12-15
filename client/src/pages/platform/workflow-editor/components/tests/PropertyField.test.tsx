import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyField from '../PropertyField';

const hoisted = vi.hoisted(() => ({
    copyTextToClipboard: vi.fn(),
}));

vi.mock('@/shared/util/clipboard-utils', () => ({
    copyTextToClipboard: hoisted.copyTextToClipboard,
}));

describe('PropertyField', () => {
    beforeEach(() => {
        hoisted.copyTextToClipboard.mockReset();
        hoisted.copyTextToClipboard.mockResolvedValue(true);
    });

    it('should copy an array item path with index 0 instead of the [index] placeholder', async () => {
        render(
            <TooltipProvider>
                <PropertyField
                    label="itemUrl"
                    parentPath="data.json.result[index]"
                    property={{name: 'itemUrl', type: 'STRING'}}
                    sampleOutput={{}}
                    workflowNodeName="firecrawl_1"
                />
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'Copy data pill'}));

        expect(hoisted.copyTextToClipboard).toHaveBeenCalledWith('${firecrawl_1.data.json.result[0].itemUrl}');
    });

    it('should copy the path of an unnamed array item with index 0', async () => {
        render(
            <TooltipProvider>
                <PropertyField
                    label="[index]"
                    parentPath="data.items"
                    property={{type: 'STRING'}}
                    sampleOutput={{}}
                    workflowNodeName="script_1"
                />
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'Copy data pill'}));

        expect(hoisted.copyTextToClipboard).toHaveBeenCalledWith('${script_1.data.items[0]}');
    });

    it('should show a check once the data pill is copied', async () => {
        render(
            <TooltipProvider>
                <PropertyField
                    label="itemUrl"
                    property={{name: 'itemUrl', type: 'STRING'}}
                    sampleOutput={{}}
                    workflowNodeName="firecrawl_1"
                />
            </TooltipProvider>
        );

        await userEvent.click(screen.getByRole('button', {name: 'Copy data pill'}));

        expect(await screen.findByRole('button', {name: 'Copied'})).toBeInTheDocument();
    });

    it('should not show the first element as the value of an unnamed top-level array', () => {
        render(
            <TooltipProvider>
                <PropertyField
                    label="textHelper_1"
                    property={{items: [{type: 'STRING'}], type: 'ARRAY'}}
                    sampleOutput={['first', 'second']}
                    workflowNodeName="textHelper_1"
                />
            </TooltipProvider>
        );

        expect(screen.queryByText('first')).not.toBeInTheDocument();
    });

    it('should not repeat a fully visible sample value as a browser tooltip', () => {
        render(
            <TooltipProvider>
                <PropertyField
                    label="status"
                    property={{name: 'status', type: 'STRING'}}
                    sampleOutput={{status: 'COMPLETED'}}
                    workflowNodeName="dataStream_1"
                />
            </TooltipProvider>
        );

        expect(screen.getByText('COMPLETED')).not.toHaveAttribute('title');
    });
});
