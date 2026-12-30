import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {AppWindowIcon, PlayIcon, SquareIcon} from 'lucide-react';

import {ChatButton} from './chat/ChatButton';

interface ViewerBarProps {
    appName?: string;
    environment?: string;
    isPreview?: boolean;
    isRunning: boolean;
    onStart?: () => void;
    onStop: () => void;
    onSwitchView?: () => void;
    ownerName?: string;
    switchViewLabel?: string;
}

export const ViewerBar = ({
    appName,
    environment,
    isPreview,
    isRunning,
    onStart,
    onStop,
    onSwitchView,
    ownerName,
    switchViewLabel,
}: ViewerBarProps) => (
    <header className="flex min-h-10 shrink-0 flex-wrap items-center gap-x-2 gap-y-1 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-3 py-1 text-sm">
        <div className="flex min-w-0 flex-1 basis-60 items-center gap-2">
            <AppWindowIcon aria-hidden className="size-4 shrink-0 text-content-neutral-secondary" />

            <span className="shrink-0 text-content-neutral-secondary">ByteChef app</span>

            {appName && <strong className="truncate font-semibold">{appName}</strong>}

            {ownerName && <span className="truncate text-content-neutral-secondary">by {ownerName}</span>}

            {isPreview && <Badge label="Preview" styleType="primary-outline" />}

            {environment && <Badge label={toEnvironmentLabel(environment)} styleType="secondary-outline" />}
        </div>

        <div className="ml-auto flex shrink-0 items-center gap-2">
            {onSwitchView && switchViewLabel && (
                <ChatButton label={switchViewLabel} onClick={onSwitchView} size="sm" variant="outline" />
            )}

            {isRunning && <Button icon={<SquareIcon />} label="Stop" onClick={onStop} size="sm" variant="ghost" />}

            {onStart && <Button icon={<PlayIcon />} label="Start again" onClick={onStart} size="sm" variant="ghost" />}
        </div>
    </header>
);

function toEnvironmentLabel(environment: string) {
    return `${environment.charAt(0).toUpperCase()}${environment.slice(1).toLowerCase()}`;
}
