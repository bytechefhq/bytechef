import {fireEvent, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFileViewer from '../AssetFileViewer';
import {toHtmlPreviewDocument} from '../htmlPreviewDocument';

const {useAssetFileContentMock} = vi.hoisted(() => ({
    useAssetFileContentMock: vi.fn(),
}));

vi.mock('../useAssetFileContent', () => ({
    default: useAssetFileContentMock,
}));

vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({
        defaultLanguage,
        onChange,
        onMount,
        options,
        value,
    }: {
        defaultLanguage: string;
        onChange: (value: string | undefined) => void;
        onMount: () => void;
        options?: {readOnly?: boolean};
        value: string;
    }) => (
        <div
            data-language={defaultLanguage}
            data-readonly={String(!!options?.readOnly)}
            data-testid="monaco-editor-mock"
        >
            {value}

            <button onClick={() => onChange('changed')} type="button">
                change
            </button>

            <button onClick={() => onChange(undefined)} type="button">
                clear
            </button>

            <button onClick={() => onMount()} type="button">
                mount
            </button>
        </div>
    ),
}));

const mockContent = (content: string, mimeType: string) =>
    useAssetFileContentMock.mockReturnValue({content, loading: false, mimeType});

const MARKDOWN_CONTENT = `# Spec

| Decision | Choice |
|---|---|
| Handover triggers | Explicit request |
| Auto-release | Never |

- [x] Attach knowledge base
`;

describe('AssetFileViewer markdown preview', () => {
    beforeEach(() => {
        useAssetFileContentMock.mockReturnValue({
            content: MARKDOWN_CONTENT,
            loading: false,
            mimeType: 'text/markdown',
        });
    });

    it('renders a GFM pipe table as a table instead of a paragraph of pipes', () => {
        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        const preview = screen.getByTestId('asset-file-markdown-preview');

        expect(preview.querySelector('table')).not.toBeNull();
        expect(preview.querySelectorAll('tbody tr')).toHaveLength(2);
        expect(screen.getByText('Handover triggers')).toBeInTheDocument();
    });

    it('renders a GFM task list as checkboxes', () => {
        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        const preview = screen.getByTestId('asset-file-markdown-preview');

        expect(preview.querySelector('input[type="checkbox"]')).not.toBeNull();
    });

    it('shows a picture from another site as a link', () => {
        mockContent('![Chart](https://attacker.example/a.png?q=secret)', 'text/markdown');

        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        const link = screen.getByRole('link', {name: 'Chart'});

        expect(link).toHaveAttribute('href', 'https://attacker.example/a.png?q=secret');
        expect(link).toHaveAttribute('target', '_blank');
        expect(link).toHaveAttribute('rel', 'noopener noreferrer');
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
    });

    it('opens a link to a site in a new tab and a link to a section in the same tab', () => {
        mockContent('[Site](https://other.example) and [Section](#section)', 'text/markdown');

        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        const siteLink = screen.getByRole('link', {name: 'Site'});

        expect(siteLink).toHaveAttribute('target', '_blank');
        expect(siteLink).toHaveAttribute('rel', 'noopener noreferrer');
        expect(screen.getByRole('link', {name: 'Section'})).not.toHaveAttribute('target');
    });

    it('shows a phone link as text without an address', () => {
        mockContent('[Call](tel:+38511234567)', 'text/markdown');

        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        expect(screen.getByText('Call')).not.toHaveAttribute('href');
    });

    it('shows a picture inside a link as the text of that link', () => {
        mockContent('[![Chart](https://attacker.example/a.png)](https://other.example)', 'text/markdown');

        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        const link = screen.getByRole('link');

        expect(link).toHaveTextContent('Chart');
        expect(link).toHaveAttribute('href', 'https://other.example');
        expect(link).not.toHaveAttribute('node');
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
    });
});

describe('AssetFileViewer states', () => {
    it('renders the loading state', () => {
        useAssetFileContentMock.mockReturnValue({content: '', loading: true, mimeType: ''});

        render(<AssetFileViewer fileId="1" name="spec.md" viewMode="preview" />);

        expect(screen.getByText('Loading…')).toBeInTheDocument();
    });

    it('renders the error message', () => {
        useAssetFileContentMock.mockReturnValue({
            content: '',
            error: 'Failed to load file (404)',
            loading: false,
            mimeType: 'text/plain',
        });

        render(<AssetFileViewer fileId="1" name="notes.txt" viewMode="preview" />);

        expect(screen.getByText('Failed to load file (404)')).toBeInTheDocument();
    });
});

describe('AssetFileViewer binary previews', () => {
    it('renders an image for image mime types regardless of view mode', () => {
        mockContent('', 'image/png');

        render(<AssetFileViewer fileId="2" name="screenshot.png" viewMode="editor" />);

        expect(screen.getByTestId('asset-file-image')).toHaveAttribute(
            'src',
            '/api/automation/internal/asset-files/2/content'
        );
    });

    it('renders a download link for PowerPoint presentations', () => {
        mockContent('', 'application/vnd.openxmlformats-officedocument.presentationml.presentation');

        render(<AssetFileViewer fileId="3" name="deck.pptx" viewMode="preview" />);

        expect(screen.getByText('PowerPoint presentation')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-download')).toHaveAttribute('download', 'deck.pptx');
    });

    it('renders a download link for Word documents', () => {
        mockContent('', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document');

        render(<AssetFileViewer fileId="3" name="report.docx" viewMode="preview" />);

        expect(screen.getByText('Word document')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-download')).toHaveAttribute('download', 'report.docx');
    });

    it('renders an inline iframe for PDF files', () => {
        mockContent('', 'application/pdf');

        render(<AssetFileViewer fileId="4" name="report.pdf" viewMode="split" />);

        expect(screen.getByTestId('asset-file-iframe')).toHaveAttribute(
            'src',
            '/api/automation/internal/asset-files/4/content?disposition=inline'
        );
    });

    it('renders only a download link for other binary files', () => {
        mockContent('', 'application/zip');

        render(<AssetFileViewer fileId="5" name="archive.zip" viewMode="preview" />);

        expect(screen.queryByTitle('archive.zip')).not.toBeInTheDocument();
        expect(screen.getByText('application/zip')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-download')).toHaveAttribute('download', 'archive.zip');
    });

    it('labels a file without a mime type as unknown', () => {
        mockContent('', '');

        render(<AssetFileViewer fileId="6" name="blob" viewMode="preview" />);

        expect(screen.getByText('Unknown type')).toBeInTheDocument();
    });
});

describe('AssetFileViewer text previews', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('renders a sandboxed iframe for HTML files', () => {
        mockContent('<h1>hi</h1>', 'text/html');

        render(<AssetFileViewer fileId="7" name="page.html" viewMode="preview" />);

        const iframe = screen.getByTitle('page.html');

        expect(screen.getByTestId('asset-file-html-preview')).toContainElement(iframe);
        expect(iframe).toHaveAttribute('sandbox', '');
    });

    it('shows an HTML file one sandboxed frame below the policy', () => {
        mockContent('<h1>hi</h1><img srcset="https://attacker.example/a.png 1x">', 'text/html');

        render(<AssetFileViewer fileId="7" name="page.html" viewMode="preview" />);

        expect(screen.getByTitle('page.html')).toHaveAttribute(
            'srcdoc',
            toHtmlPreviewDocument('<h1>hi</h1><img srcset="https://attacker.example/a.png 1x">', 'page.html')
        );
    });

    it('says that an HTML file that still changes after the last pass cannot be previewed', () => {
        vi.spyOn(DOMParser.prototype, 'parseFromString').mockImplementation(() => {
            const changingDocument = document.implementation.createHTMLDocument();

            changingDocument.body.innerHTML = '<link>';

            return changingDocument;
        });

        mockContent('<h1>hi</h1>', 'text/html');

        render(<AssetFileViewer fileId="7" name="page.html" viewMode="preview" />);

        expect(screen.getByText('This file cannot be previewed.')).toBeInTheDocument();
        expect(screen.getByText('page.html')).toBeInTheDocument();
        expect(screen.getByTestId('asset-file-download')).toHaveAttribute(
            'href',
            '/api/automation/internal/asset-files/7/content'
        );
        expect(screen.queryByTitle('page.html')).not.toBeInTheDocument();
    });

    it('renders plain text in a pre block', () => {
        mockContent('just text', 'text/plain');

        render(<AssetFileViewer fileId="8" name="notes.txt" viewMode="preview" />);

        expect(screen.getByText('just text').tagName).toBe('PRE');
    });

    it('prefers the editor content over the fetched content', () => {
        mockContent('fetched', 'text/plain');

        render(<AssetFileViewer editorContent="edited" fileId="8" name="notes.txt" viewMode="preview" />);

        expect(screen.getByText('edited')).toBeInTheDocument();
        expect(screen.queryByText('fetched')).not.toBeInTheDocument();
    });

    it('parses quoted fields, escaped quotes and CRLF line endings in CSV files', () => {
        mockContent('name,quote\r\n"Doe, Jane","say ""hi"""\r\nlast,row', 'text/csv');

        render(<AssetFileViewer fileId="9" name="data.csv" viewMode="preview" />);

        const rows = screen.getByTestId('asset-file-csv-preview').querySelectorAll('tr');

        expect(rows).toHaveLength(3);
        expect(screen.getByText('Doe, Jane')).toBeInTheDocument();
        expect(screen.getByText('say "hi"')).toBeInTheDocument();
        expect(screen.getByText('row')).toBeInTheDocument();
        expect(screen.queryByText(/Preview truncated/)).not.toBeInTheDocument();
    });

    it('detects CSV files by extension and truncates long previews', () => {
        const content = Array.from({length: 600}, (_, index) => `row${index},value`).join('\n');

        mockContent(content, 'text/plain');

        render(<AssetFileViewer fileId="10" name="large.csv" viewMode="preview" />);

        expect(screen.getByTestId('asset-file-csv-preview').querySelectorAll('tr')).toHaveLength(500);
        expect(screen.getByText(/Preview truncated to the first 500 rows/)).toBeInTheDocument();
    });
});

describe('AssetFileViewer editor', () => {
    it('renders an editable editor that reports content changes', () => {
        const handleEditorContentChange = vi.fn();

        mockContent('{"a":1}', 'application/json');

        render(
            <AssetFileViewer
                fileId="11"
                name="data.json"
                onEditorContentChange={handleEditorContentChange}
                viewMode="editor"
            />
        );

        const editor = screen.getByTestId('monaco-editor-mock');

        expect(editor).toHaveAttribute('data-language', 'json');
        expect(editor).toHaveAttribute('data-readonly', 'false');

        fireEvent.click(screen.getByText('change'));
        fireEvent.click(screen.getByText('clear'));
        fireEvent.click(screen.getByText('mount'));

        expect(handleEditorContentChange).toHaveBeenNthCalledWith(1, 'changed');
        expect(handleEditorContentChange).toHaveBeenNthCalledWith(2, '');
    });

    it('renders a read-only editor without a change handler', () => {
        mockContent('text', 'text/plain');

        render(<AssetFileViewer fileId="12" name="notes.txt" viewMode="editor" />);

        expect(screen.getByTestId('monaco-editor-mock')).toHaveAttribute('data-readonly', 'true');

        fireEvent.click(screen.getByText('change'));
    });

    it('renders the editor next to the preview in split mode', () => {
        mockContent('# Title', 'text/markdown');

        render(<AssetFileViewer fileId="13" name="spec.md" viewMode="split" />);

        expect(screen.getByTestId('monaco-editor-mock')).toHaveAttribute('data-language', 'markdown');
        expect(screen.getByTestId('asset-file-markdown-preview')).toBeInTheDocument();
    });

    it.each([
        ['text/html', 'page.html', 'html'],
        ['text/css', 'style.css', 'css'],
        ['text/javascript', 'script.js', 'javascript'],
        ['text/x-python', 'script.py', 'python'],
        ['text/x-java', 'Main.java', 'java'],
        ['text/yaml', 'config.yaml', 'yaml'],
        ['text/plain', 'query.sql', 'sql'],
        ['text/plain', 'component.TSX', 'typescript'],
        ['text/plain', 'config.yml', 'yaml'],
        ['text/plain', 'notes.txt', 'plaintext'],
        ['text/plain', 'README', 'plaintext'],
    ])('picks the editor language for %s %s', (mimeType, name, language) => {
        mockContent('content', mimeType);

        render(<AssetFileViewer fileId="14" name={name} viewMode="editor" />);

        expect(screen.getByTestId('monaco-editor-mock')).toHaveAttribute('data-language', language);
    });
});

describe('AssetFileViewer charts', () => {
    const CHART_CONTENT = '{"type":"bar","xKey":"month","yKeys":["revenue"],"data":[{"month":"Jan","revenue":10}]}';

    it.each(['sales.chart.json', 'sales.chart-2.json'])('draws %s in the preview', async (name) => {
        mockContent(CHART_CONTENT, 'application/json');

        render(<AssetFileViewer fileId="15" name={name} viewMode="preview" />);

        expect(await screen.findByTestId('asset-file-chart')).toBeInTheDocument();
    });

    it('draws the edited chart next to its JSON in split mode', async () => {
        mockContent(CHART_CONTENT, 'application/json');

        render(<AssetFileViewer editorContent="{" fileId="15" name="sales.chart.json" viewMode="split" />);

        expect(await screen.findByTestId('asset-file-chart-error')).toBeInTheDocument();
        expect(screen.getByTestId('monaco-editor-mock')).toHaveAttribute('data-language', 'json');
    });

    it('keeps the editor when the chart library cannot draw the values', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 0, 600, 400));

        const content = '{"type":"bar","xKey":"x","yKeys":["y"],"data":[{"x":"a","y":0},{"x":"b","y":5e-324}]}';

        mockContent(content, 'application/json');

        render(<AssetFileViewer fileId="15" name="sales.chart.json" viewMode="split" />);

        expect(await screen.findByTestId('asset-file-chart-failure')).toBeInTheDocument();
        expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('5e-324');
    });

    it('shows the JSON of a chart in the editor and other JSON files as text', () => {
        mockContent(CHART_CONTENT, 'application/json');

        const {rerender} = render(<AssetFileViewer fileId="15" name="sales.chart.json" viewMode="editor" />);

        expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('revenue');

        rerender(<AssetFileViewer fileId="15" name="sales.json" viewMode="preview" />);

        expect(screen.getByText(CHART_CONTENT).tagName).toBe('PRE');
    });
});
