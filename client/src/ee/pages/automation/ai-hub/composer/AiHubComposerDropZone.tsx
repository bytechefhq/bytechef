import {DragEvent, ReactNode, useRef, useState} from 'react';

interface AiHubComposerDropZonePropsI {
    children: ReactNode;
    disabled: boolean;
    onFilesDrop: (files: File[]) => void;
}

const AiHubComposerDropZone = ({children, disabled, onFilesDrop}: AiHubComposerDropZonePropsI) => {
    const [dragActive, setDragActive] = useState(false);

    const dragDepthRef = useRef(0);

    const isFileDrag = (event: DragEvent<HTMLDivElement>) => !disabled && event.dataTransfer.types.includes('Files');

    const handleDragEnter = (event: DragEvent<HTMLDivElement>) => {
        if (!isFileDrag(event)) {
            return;
        }

        event.preventDefault();

        dragDepthRef.current += 1;

        setDragActive(true);
    };

    const handleDragOver = (event: DragEvent<HTMLDivElement>) => {
        if (!isFileDrag(event)) {
            return;
        }

        event.preventDefault();

        event.dataTransfer.dropEffect = 'copy';
    };

    const handleDragLeave = (event: DragEvent<HTMLDivElement>) => {
        if (!isFileDrag(event)) {
            return;
        }

        dragDepthRef.current = Math.max(0, dragDepthRef.current - 1);

        if (dragDepthRef.current === 0) {
            setDragActive(false);
        }
    };

    const handleDrop = (event: DragEvent<HTMLDivElement>) => {
        if (!isFileDrag(event)) {
            return;
        }

        event.preventDefault();

        dragDepthRef.current = 0;

        setDragActive(false);

        onFilesDrop(Array.from(event.dataTransfer.files));
    };

    return (
        <div
            className="relative"
            data-testid="ai-hub-composer-drop-zone"
            onDragEnter={handleDragEnter}
            onDragLeave={handleDragLeave}
            onDragOver={handleDragOver}
            onDrop={handleDrop}
        >
            {children}

            {dragActive && (
                <div className="pointer-events-none absolute inset-0 z-10 flex items-center justify-center rounded-2xl border-2 border-dashed border-stroke-brand-primary bg-surface-brand-secondary text-sm font-medium text-content-brand-primary">
                    Drop files to attach
                </div>
            )}
        </div>
    );
};

export default AiHubComposerDropZone;
