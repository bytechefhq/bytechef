import {render, screen} from '@testing-library/react';
import {expect, it, vi} from 'vitest';

import AssetFileViewer from '../AssetFileViewer';

vi.mock('../AssetFileChartPane', () => Promise.reject(new Error('Failed to fetch dynamically imported module')));

vi.mock('../useAssetFileContent', () => ({
    default: () => ({content: 'chart', loading: false, mimeType: 'application/json'}),
}));

vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({value}: {value: string}) => <div data-testid="monaco-editor-mock">{value}</div>,
}));

it('keeps the editor when the chart pane cannot be loaded', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});

    render(<AssetFileViewer fileId="1" name="sales.chart.json" viewMode="split" />);

    expect(await screen.findByTestId('asset-file-chart-failure')).toBeInTheDocument();
    expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('chart');
});
