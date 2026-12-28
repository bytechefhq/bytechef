import {FileError, loadPicture, type RowId, type TableFile, type TableFileUpload} from '@bytechef/app/files';
import {useEffect, useRef, useState} from 'react';

export interface PictureProps {
    alt: string;
    column: string;
    file: TableFile | TableFileUpload | null;
    rowId: RowId;
    size?: 'large' | 'medium' | 'small';
    tableKey: string;
}

type RowPictureProps = Required<Omit<PictureProps, 'file'>>;

interface FailedPictureI {
    askAgain: () => void;
    askedAt: number;
}

interface PictureStateI {
    address?: string;
    message?: string;
}

const BOX_CLASSES = {
    large: 'aspect-square w-full max-w-160 min-w-16',
    medium: 'size-40 flex-none',
    small: 'size-16 flex-none',
};

const FAILED_MESSAGE = 'The picture could not be loaded';
const MINIMUM_RATIO = 0.01;
const REPEAT_TIME = 60_000;
const VIEW_MARGIN = '200px';

const failedPictures = new Set<FailedPictureI>();

let nextAskTime = 0;
let timeoutId: ReturnType<typeof setTimeout> | undefined;

export function Picture({alt, column, file, rowId, size = 'medium', tableKey}: PictureProps) {
    if (!file || !('id' in file) || !file.isPicture) {
        return null;
    }

    return (
        <RowPicture
            alt={alt}
            column={column}
            key={JSON.stringify([tableKey, column, rowId, file.id])}
            rowId={rowId}
            size={size}
            tableKey={tableKey}
        />
    );
}

function RowPicture({alt, column, rowId, size, tableKey}: RowPictureProps) {
    const [isNear, setIsNear] = useState(false);
    const [picture, setPicture] = useState<PictureStateI>({});

    const boxRef = useRef<HTMLDivElement>(null);

    const {address, message} = picture;

    const isSmall = size === 'small';
    const isWanted = isNear || address !== undefined;
    const texts = [message, alt].filter(Boolean);

    const boxProps = isSmall ? {'aria-label': texts.join('. '), role: 'img'} : {};
    const text = texts.join('\n');

    useEffect(() => {
        const observer = new IntersectionObserver(
            (entries) => setIsNear((entries.at(-1)?.intersectionRatio ?? 0) >= MINIMUM_RATIO),
            {root: document, rootMargin: VIEW_MARGIN, threshold: [0, MINIMUM_RATIO]}
        );

        observer.observe(boxRef.current!);

        return () => observer.disconnect();
    }, []);

    useEffect(() => {
        if (!isWanted) {
            return;
        }

        const controller = new AbortController();

        const {signal} = controller;

        const failedPicture: FailedPictureI = {askAgain: () => void load(), askedAt: 0};

        let loadedAddress: string | undefined;

        const load = async () => {
            failedPicture.askedAt = performance.now();

            try {
                const blob = await loadPicture({column, rowId, signal, tableKey});

                if (!signal.aborted) {
                    loadedAddress = URL.createObjectURL(blob);

                    setPicture({address: loadedAddress});
                    askAllAgain();
                }
            } catch (reason) {
                if (signal.aborted) {
                    return;
                }

                const fileError =
                    reason instanceof FileError ? reason : new FileError(FAILED_MESSAGE, {canRetry: true});

                setPicture({message: fileError.message});

                if (fileError.canRetry) {
                    addFailedPicture(failedPicture);
                }
            }
        };

        void load();

        return () => {
            controller.abort();

            removeFailedPicture(failedPicture);

            if (loadedAddress) {
                URL.revokeObjectURL(loadedAddress);
            }

            setPicture({});
        };
    }, [column, isWanted, rowId, tableKey]);

    return (
        <div className={`relative ${BOX_CLASSES[size]}`} ref={boxRef}>
            {address ? (
                <img
                    alt={alt}
                    className="absolute inset-0 size-full object-scale-down"
                    decoding="async"
                    onError={() => setPicture({message: FAILED_MESSAGE})}
                    src={address}
                />
            ) : (
                <div
                    {...boxProps}
                    className={`absolute inset-0 size-full overflow-hidden rounded-md border bg-background wrap-anywhere whitespace-pre-line text-muted-foreground ${isSmall ? 'p-0.5 text-[10px]/3' : 'p-1.5 text-xs/4'}`}
                    dir="auto"
                    title={message && text}
                >
                    {isSmall ? message && (alt || '!') : text}
                </div>
            )}
        </div>
    );
}

function addFailedPicture(failedPicture: FailedPictureI) {
    if (failedPictures.size === 0) {
        nextAskTime = performance.now() + REPEAT_TIME;
    }

    failedPictures.add(failedPicture);

    askOldestLater();
}

function askAllAgain() {
    if (document.hidden) {
        return;
    }

    const now = performance.now();

    for (const failedPicture of [...failedPictures]) {
        if (now - failedPicture.askedAt >= REPEAT_TIME) {
            askAgain(failedPicture);
        }
    }
}

function askAgain(failedPicture: FailedPictureI) {
    removeFailedPicture(failedPicture);

    failedPicture.askAgain();
}

function askOldest() {
    const [oldestPicture] = failedPictures;

    nextAskTime = performance.now() + REPEAT_TIME;

    if (oldestPicture) {
        askAgain(oldestPicture);
    }
}

function askOldestLater() {
    clearTimeout(timeoutId);

    if (failedPictures.size === 0) {
        document.removeEventListener('visibilitychange', askOldestLater);

        return;
    }

    document.addEventListener('visibilitychange', askOldestLater);

    if (!document.hidden) {
        timeoutId = setTimeout(askOldest, Math.max(0, nextAskTime - performance.now()));
    }
}

function removeFailedPicture(failedPicture: FailedPictureI) {
    if (failedPictures.delete(failedPicture)) {
        askOldestLater();
    }
}
