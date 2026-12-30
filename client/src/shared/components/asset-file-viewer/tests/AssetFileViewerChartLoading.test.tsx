import {act, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {chartPaneFactoryMock, useAssetFileContentMock} = vi.hoisted(() => ({
    chartPaneFactoryMock: vi.fn(),
    useAssetFileContentMock: vi.fn(),
}));

vi.mock('../AssetFileChartPane', () => chartPaneFactoryMock());

vi.mock('../useAssetFileContent', () => ({default: useAssetFileContentMock}));

vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({value}: {value: string}) => <div data-testid="monaco-editor-mock">{value}</div>,
}));

const ChartPaneMock = ({content}: {content: string}) => {
    if (content === 'broken') {
        throw new Error('The chart is broken');
    }

    return <div data-testid="chart-pane-mock">{content}</div>;
};

describe('AssetFileViewer chart loading', () => {
    beforeEach(() => {
        vi.resetModules();
        chartPaneFactoryMock.mockReset();
        useAssetFileContentMock.mockReturnValue({content: 'chart', loading: false, mimeType: 'application/json'});
        vi.spyOn(console, 'error').mockImplementation(() => {});
    });

    it('does not load the chart pane for other JSON files', async () => {
        const {default: AssetFileViewer} = await import('../AssetFileViewer');

        render(<AssetFileViewer fileId="1" name="sales.json" viewMode="preview" />);

        await act(async () => {});

        expect(screen.getByText('chart')).toBeInTheDocument();
        expect(chartPaneFactoryMock).not.toHaveBeenCalled();
    });

    it('shows that the chart is loading until the pane arrives', async () => {
        const {promise, resolve} = Promise.withResolvers<unknown>();

        chartPaneFactoryMock.mockReturnValue(promise);

        const {default: AssetFileViewer} = await import('../AssetFileViewer');

        render(<AssetFileViewer fileId="1" name="sales.chart.json" viewMode="preview" />);

        expect(screen.getByText('Loading…')).toBeInTheDocument();

        resolve({default: ChartPaneMock});

        expect(await screen.findByTestId('chart-pane-mock')).toHaveTextContent('chart');
        expect(chartPaneFactoryMock).toHaveBeenCalledTimes(1);
    });

    it('keeps the editor when a chart throws and draws it again after a change', async () => {
        chartPaneFactoryMock.mockResolvedValue({default: ChartPaneMock});

        const {default: AssetFileViewer} = await import('../AssetFileViewer');

        const renderViewer = (editorContent: string) => (
            <AssetFileViewer editorContent={editorContent} fileId="1" name="sales.chart.json" viewMode="split" />
        );

        const {rerender} = render(renderViewer('broken'));

        expect(await screen.findByTestId('asset-file-chart-failure')).toBeInTheDocument();
        expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('broken');

        rerender(renderViewer('fixed'));

        expect(await screen.findByTestId('chart-pane-mock')).toHaveTextContent('fixed');

        rerender(renderViewer('broken'));

        expect(await screen.findByTestId('asset-file-chart-failure')).toBeInTheDocument();
        expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('broken');
    });
});
