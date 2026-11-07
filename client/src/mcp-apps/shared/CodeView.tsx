import hljs from 'highlight.js/lib/common';
import {useMemo} from 'react';

import 'highlight.js/styles/github.css';

export interface CodeDataI {
    language?: string;
    name?: string;
    source: string;
}

interface CodeViewProps {
    data: CodeDataI;
}

export default function CodeView({data}: CodeViewProps) {
    const highlightedSource = useMemo(() => {
        if (data.language && hljs.getLanguage(data.language)) {
            return hljs.highlight(data.source, {language: data.language}).value;
        }

        return hljs.highlightAuto(data.source).value;
    }, [data.language, data.source]);

    return (
        <div className="flex h-full flex-col overflow-hidden bg-surface-neutral-primary">
            {data.name ? (
                <div className="border-b border-stroke-neutral-secondary px-4 py-3 text-sm font-medium text-content-neutral-secondary">
                    {data.name}
                </div>
            ) : null}

            <pre className="m-0 flex-1 overflow-auto p-4 text-sm leading-relaxed break-words whitespace-pre-wrap">
                <code className="text-content-neutral-primary" dangerouslySetInnerHTML={{__html: highlightedSource}} />
            </pre>
        </div>
    );
}
