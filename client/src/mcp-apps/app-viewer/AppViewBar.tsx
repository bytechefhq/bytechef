import {TooltipIconButton} from '@/app-runtime/viewer/TooltipIconButton';
import {ViewerButtons} from '@/app-runtime/viewer/ViewerButtons';
import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {AppWindowIcon, ExternalLinkIcon, RotateCwIcon} from 'lucide-react';

import type {ViewerBarProps} from '@/app-runtime/viewer/ViewerBar';

interface AppViewBarProps extends ViewerBarProps {
    isFollowing: boolean;
    onOpenPreview?: () => void;
    problem?: string;
    themeClassName?: string;
}

export const AppViewBar = ({
    appName,
    isFollowing,
    onOpenPreview,
    onPress,
    problem,
    selectButtonRef,
    state,
    themeClassName,
}: AppViewBarProps) => (
    <header className={themeClassName}>
        <div className="flex min-h-10 flex-wrap items-center gap-x-2 gap-y-1 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-3 py-1 text-sm text-content-neutral-primary">
            <div className="flex min-w-0 flex-1 basis-60 items-center gap-2">
                <AppWindowIcon aria-hidden className="size-4 shrink-0 text-content-neutral-secondary" />

                {appName && <strong className="truncate font-semibold">{appName}</strong>}

                <span className="truncate text-content-neutral-secondary">Sample data, nothing is saved</span>
            </div>

            <div className="ml-auto flex shrink-0 items-center gap-2">
                <TooltipProvider>
                    <ViewerButtons onPress={onPress} selectButtonRef={selectButtonRef} state={state} />

                    {!state.isStartable && (
                        <TooltipIconButton icon={<RotateCwIcon />} label="Reload" onClick={() => onPress('reload')} />
                    )}

                    {onOpenPreview && (
                        <TooltipIconButton
                            icon={<ExternalLinkIcon />}
                            label="Open in ByteChef"
                            onClick={onOpenPreview}
                            tooltip="Open the preview in ByteChef, with the data of Development"
                        />
                    )}
                </TooltipProvider>
            </div>

            {!isFollowing && (
                <p className="basis-full" role="status">
                    This view no longer follows your changes. Reload it to see the latest version.
                </p>
            )}

            {problem && (
                <p className="basis-full" role="alert">
                    {problem}
                </p>
            )}
        </div>
    </header>
);
