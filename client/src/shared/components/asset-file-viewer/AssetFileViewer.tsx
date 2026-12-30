import MonacoEditorWrapper from '@/shared/components/MonacoEditorWrapper';
import {markdownComponents} from '@/shared/components/markdown/markdownComponents';
import LazyLoadWrapper from '@/shared/error/LazyLoadWrapper';
import {DownloadIcon, FileTextIcon} from 'lucide-react';
import {lazy, useMemo} from 'react';
import Markdown from 'react-markdown';
import remarkGfm from 'remark-gfm';

import {getAssetFileContentUrl} from './assetFileContentUrl';
import {isChartFile} from './chartFile';
import {toHtmlPreviewDocument} from './htmlPreviewDocument';
import useAssetFileContent from './useAssetFileContent';

const AssetFileChartPane = lazy(() => import('./AssetFileChartPane'));

export type AssetFileViewerModeType = 'editor' | 'preview' | 'split';

interface AssetFileViewerProps {
    contentRevision?: string;
    editorContent?: string;
    fileId: string;
    name: string;
    onEditorContentChange?: (value: string) => void;
    viewMode: AssetFileViewerModeType;
}

const isTextualMimeType = (mimeType: string): boolean =>
    mimeType.startsWith('text/') || mimeType === 'application/json';

const languageForMimeType = (mimeType: string, name: string): string => {
    if (mimeType === 'application/json') return 'json';
    if (mimeType === 'text/markdown') return 'markdown';
    if (mimeType === 'text/html') return 'html';
    if (mimeType === 'text/css') return 'css';
    if (mimeType === 'text/javascript') return 'javascript';
    if (mimeType === 'text/x-python') return 'python';
    if (mimeType === 'text/x-java') return 'java';
    if (mimeType === 'text/yaml') return 'yaml';

    const dotIndex = name.lastIndexOf('.');

    if (dotIndex < 0) return 'plaintext';

    const extension = name.slice(dotIndex + 1).toLowerCase();

    return (
        (
            {
                css: 'css',
                html: 'html',
                java: 'java',
                js: 'javascript',
                json: 'json',
                md: 'markdown',
                py: 'python',
                sql: 'sql',
                ts: 'typescript',
                tsx: 'typescript',
                yaml: 'yaml',
                yml: 'yaml',
            } as Record<string, string>
        )[extension] ?? 'plaintext'
    );
};

const noop = () => {};

const IMAGE_MIME_TYPES = new Set(['image/gif', 'image/jpeg', 'image/png', 'image/svg+xml', 'image/webp']);

const DOCX_MIME_TYPE = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document';

const PPTX_MIME_TYPE = 'application/vnd.openxmlformats-officedocument.presentationml.presentation';

const DOWNLOAD_DESCRIPTIONS: Record<string, string> = {
    [DOCX_MIME_TYPE]: 'Word document',
    [PPTX_MIME_TYPE]: 'PowerPoint presentation',
};

const CSV_PREVIEW_MAX_ROWS = 500;

const isCsvFile = (mimeType: string, name: string): boolean => mimeType === 'text/csv' || name.endsWith('.csv');

const parseCsvPreview = (content: string): string[][] => {
    const rows: string[][] = [];

    let currentField = '';
    let currentRow: string[] = [];
    let insideQuotes = false;

    for (let index = 0; index < content.length; index++) {
        const character = content[index];

        if (insideQuotes) {
            if (character === '"') {
                if (content[index + 1] === '"') {
                    currentField += '"';
                    index++;
                } else {
                    insideQuotes = false;
                }
            } else {
                currentField += character;
            }
        } else if (character === '"') {
            insideQuotes = true;
        } else if (character === ',') {
            currentRow.push(currentField);
            currentField = '';
        } else if (character === '\n' || character === '\r') {
            if (character === '\r' && content[index + 1] === '\n') {
                index++;
            }

            currentRow.push(currentField);
            currentField = '';
            rows.push(currentRow);
            currentRow = [];

            if (rows.length >= CSV_PREVIEW_MAX_ROWS) {
                return rows;
            }
        } else {
            currentField += character;
        }
    }

    if (currentField !== '' || currentRow.length > 0) {
        currentRow.push(currentField);
        rows.push(currentRow);
    }

    return rows;
};

interface PanePropsI {
    content: string;
    contentRevision?: string;
    fileId: string;
    mimeType: string;
    name: string;
    onContentChange?: (value: string) => void;
}

const LoadingPane = () => (
    <div className="flex size-full items-center justify-center text-sm text-muted-foreground">Loading…</div>
);

const ChartErrorPane = () => (
    <div
        className="flex size-full flex-col items-center justify-center gap-2 p-8 text-center"
        data-testid="asset-file-chart-failure"
    >
        <p className="text-sm font-medium">This chart could not be drawn.</p>

        <p className="text-xs text-muted-foreground">Change its values, or reload the page to try again.</p>
    </div>
);

const EditorPane = ({content, mimeType, name, onContentChange}: PanePropsI) => {
    const language = useMemo(() => languageForMimeType(mimeType, name), [mimeType, name]);

    return (
        <div className="size-full">
            <MonacoEditorWrapper
                defaultLanguage={language}
                onChange={onContentChange ? (value) => onContentChange(value ?? '') : noop}
                onMount={noop}
                options={onContentChange ? undefined : {readOnly: true}}
                value={content}
            />
        </div>
    );
};

const CsvPreviewPane = ({content}: {content: string}) => {
    const rows = useMemo(() => parseCsvPreview(content), [content]);

    return (
        <div className="size-full overflow-auto p-2" data-testid="asset-file-csv-preview">
            <table className="w-full border-collapse text-xs">
                <tbody>
                    {rows.map((row, rowIndex) => (
                        <tr key={rowIndex}>
                            {row.map((cell, cellIndex) => (
                                <td className="border border-border/50 px-2 py-1" key={cellIndex}>
                                    {cell}
                                </td>
                            ))}
                        </tr>
                    ))}
                </tbody>
            </table>

            {rows.length >= CSV_PREVIEW_MAX_ROWS && (
                <p className="p-2 text-xs text-muted-foreground">
                    Preview truncated to the first {CSV_PREVIEW_MAX_ROWS} rows. Download the file for the full data.
                </p>
            )}
        </div>
    );
};

const DownloadPane = ({
    contentRevision,
    description,
    fileId,
    name,
}: {
    contentRevision?: string;
    description: string;
    fileId: string;
    name: string;
}) => (
    <div className="flex size-full flex-col items-center justify-center gap-3 p-8 text-center">
        <FileTextIcon className="size-12 text-muted-foreground" />

        <div>
            <p className="text-sm font-medium">{name}</p>

            <p className="text-xs text-muted-foreground">{description}</p>
        </div>

        <a
            className="inline-flex items-center gap-1 rounded-md border border-stroke-neutral-secondary bg-surface-main px-3 py-1.5 text-xs font-medium text-content-neutral-primary hover:bg-accent"
            data-testid="asset-file-download"
            download={name}
            href={getAssetFileContentUrl(fileId, {contentRevision})}
        >
            <DownloadIcon className="size-3.5" />
            Download / Open externally
        </a>
    </div>
);

const HtmlPreviewPane = ({
    content,
    contentRevision,
    fileId,
    name,
}: {
    content: string;
    contentRevision?: string;
    fileId: string;
    name: string;
}) => {
    const previewDocument = useMemo(() => toHtmlPreviewDocument(content, name), [content, name]);

    if (previewDocument === undefined) {
        return (
            <DownloadPane
                contentRevision={contentRevision}
                description="This file cannot be previewed."
                fileId={fileId}
                name={name}
            />
        );
    }

    return (
        <div className="size-full" data-testid="asset-file-html-preview">
            <iframe className="size-full border-0" sandbox="" srcDoc={previewDocument} title={name} />
        </div>
    );
};

const PreviewPane = ({content, contentRevision, fileId, mimeType, name}: PanePropsI) => {
    if (IMAGE_MIME_TYPES.has(mimeType)) {
        return (
            <div className="flex size-full items-center justify-center overflow-auto bg-surface-neutral-primary p-4">
                <img
                    alt={name}
                    className="max-h-full max-w-full object-contain"
                    data-testid="asset-file-image"
                    src={getAssetFileContentUrl(fileId, {contentRevision})}
                />
            </div>
        );
    }

    if (mimeType === 'application/pdf') {
        return (
            <iframe
                className="size-full border-0 bg-surface-neutral-primary"
                data-testid="asset-file-iframe"
                src={getAssetFileContentUrl(fileId, {contentRevision, inline: true})}
                title={name}
            />
        );
    }

    if (!isTextualMimeType(mimeType)) {
        return (
            <DownloadPane
                contentRevision={contentRevision}
                description={DOWNLOAD_DESCRIPTIONS[mimeType] || mimeType || 'Unknown type'}
                fileId={fileId}
                name={name}
            />
        );
    }

    if (isChartFile(name)) {
        return (
            <LazyLoadWrapper errorFallback={<ChartErrorPane />} fallback={<LoadingPane />} resetKey={content}>
                <AssetFileChartPane content={content} />
            </LazyLoadWrapper>
        );
    }

    if (mimeType === 'text/markdown') {
        return (
            <div
                className="prose prose-sm size-full max-w-none overflow-auto p-4 dark:prose-invert prose-table:block prose-table:overflow-x-auto"
                data-testid="asset-file-markdown-preview"
            >
                <Markdown components={markdownComponents} remarkPlugins={[remarkGfm]}>
                    {content}
                </Markdown>
            </div>
        );
    }

    if (isCsvFile(mimeType, name)) {
        return <CsvPreviewPane content={content} />;
    }

    if (mimeType === 'text/html') {
        return <HtmlPreviewPane content={content} contentRevision={contentRevision} fileId={fileId} name={name} />;
    }

    return <pre className="size-full overflow-auto p-4 text-xs">{content}</pre>;
};

const AssetFileViewer = ({
    contentRevision,
    editorContent,
    fileId,
    name,
    onEditorContentChange,
    viewMode,
}: AssetFileViewerProps) => {
    const {content, error, loading, mimeType} = useAssetFileContent(fileId, contentRevision);

    const effectiveContent = editorContent ?? content;

    if (loading) {
        return <LoadingPane />;
    }

    if (error) {
        return <div className="flex size-full items-center justify-center p-4 text-sm text-destructive">{error}</div>;
    }

    if (IMAGE_MIME_TYPES.has(mimeType) || mimeType === PPTX_MIME_TYPE || !isTextualMimeType(mimeType)) {
        return (
            <PreviewPane
                content={effectiveContent}
                contentRevision={contentRevision}
                fileId={fileId}
                mimeType={mimeType}
                name={name}
            />
        );
    }

    if (viewMode === 'editor') {
        return (
            <EditorPane
                content={effectiveContent}
                fileId={fileId}
                mimeType={mimeType}
                name={name}
                onContentChange={onEditorContentChange}
            />
        );
    }

    if (viewMode === 'preview') {
        return (
            <PreviewPane
                content={effectiveContent}
                contentRevision={contentRevision}
                fileId={fileId}
                mimeType={mimeType}
                name={name}
            />
        );
    }

    return (
        <div className="flex size-full">
            <div className="size-full min-w-0 flex-1 border-r">
                <EditorPane
                    content={effectiveContent}
                    fileId={fileId}
                    mimeType={mimeType}
                    name={name}
                    onContentChange={onEditorContentChange}
                />
            </div>

            <div className="size-full min-w-0 flex-1">
                <PreviewPane
                    content={effectiveContent}
                    contentRevision={contentRevision}
                    fileId={fileId}
                    mimeType={mimeType}
                    name={name}
                />
            </div>
        </div>
    );
};

export default AssetFileViewer;
