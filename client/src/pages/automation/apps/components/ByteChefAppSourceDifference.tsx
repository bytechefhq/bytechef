import {describeHiddenCharacters, toVisibleSource} from '@/pages/automation/apps/byteChefAppSourceText';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import ErrorBoundary from '@/shared/error/ErrorBoundary';
import {Suspense, lazy, useCallback, useEffect, useMemo, useRef, useState} from 'react';

import type {editor} from 'monaco-editor';

const MonacoDiffEditorWrapper = lazy(() => import('@/shared/components/MonacoDiffEditorWrapper'));

export const SOURCE_NOT_SHOWN = 'The source could not be shown. Reload the page.';

const REVIEW_DIFF_OPTIONS: editor.IDiffEditorConstructionOptions = {
    diffWordWrap: 'on',
    folding: false,
    glyphMargin: false,
    ignoreTrimWhitespace: false,
    lineDecorationsWidth: 12,
    lineNumbersMinChars: 3,
    renderGutterMenu: false,
    renderMarginRevertIcon: false,
    renderOverviewRuler: false,
    stopRenderingLineAfter: -1,
    wordWrap: 'on',
};

const SourceNotShown = ({onShowFailed}: {onShowFailed?: () => void}) => {
    const onShowFailedRef = useRef(onShowFailed);

    useEffect(() => onShowFailedRef.current?.(), []);

    return (
        <p className="p-3 text-sm text-content-destructive-primary" role="alert">
            {SOURCE_NOT_SHOWN}
        </p>
    );
};

interface ByteChefAppSourceDifferenceProps {
    currentSource: string;
    onShowFailed?: () => void;
    onShown?: () => void;
    previousSource?: string | null;
}

const ByteChefAppSourceDifference = ({
    currentSource,
    onShowFailed,
    onShown,
    previousSource,
}: ByteChefAppSourceDifferenceProps) => {
    const [loadFailed, setLoadFailed] = useState(false);

    const handleLoadError = useCallback(() => setLoadFailed(true), []);

    const visibleCurrentSource = useMemo(() => toVisibleSource(currentSource), [currentSource]);

    const visiblePreviousSource = useMemo(() => toVisibleSource(previousSource ?? ''), [previousSource]);

    const hiddenCharacterWarning = describeHiddenCharacters(visibleCurrentSource.hiddenCharacterCount);

    return (
        <>
            {hiddenCharacterWarning && <p className="text-sm text-content-warning-primary">{hiddenCharacterWarning}</p>}

            <div className="h-96 overflow-hidden rounded-md border">
                {loadFailed ? (
                    <SourceNotShown onShowFailed={onShowFailed} />
                ) : (
                    <ErrorBoundary fallback={<SourceNotShown onShowFailed={onShowFailed} />}>
                        <Suspense fallback={<MonacoEditorLoader />}>
                            <MonacoDiffEditorWrapper
                                className="size-full"
                                language="typescript"
                                modified={visibleCurrentSource.text}
                                onLoadError={handleLoadError}
                                onMount={onShown}
                                options={REVIEW_DIFF_OPTIONS}
                                original={visiblePreviousSource.text}
                            />
                        </Suspense>
                    </ErrorBoundary>
                )}
            </div>
        </>
    );
};

export default ByteChefAppSourceDifference;
