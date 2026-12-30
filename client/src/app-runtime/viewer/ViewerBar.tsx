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
    <header className="flex h-10 shrink-0 items-center gap-2 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-3 text-sm">
        <AppWindowIcon aria-hidden className="size-4 shrink-0 text-content-neutral-secondary" />

        <span className="shrink-0 text-content-neutral-secondary">ByteChef app</span>

        {appName && <strong className="truncate font-semibold">{appName}</strong>}

        {ownerName && <span className="truncate text-content-neutral-secondary">by {ownerName}</span>}

        {isPreview && <Badge label="Preview" styleType="primary-outline" />}

        {environment && <Badge label={toEnvironmentLabel(environment)} styleType="secondary-outline" />}

        <span className="flex-1" />

        {onSwitchView && switchViewLabel && (
            <ChatButton label={switchViewLabel} onClick={onSwitchView} size="sm" variant="outline" />
        )}

        {isRunning && <Button icon={<SquareIcon />} label="Stop" onClick={onStop} size="sm" variant="ghost" />}

        {onStart && <Button icon={<PlayIcon />} label="Start again" onClick={onStart} size="sm" variant="ghost" />}
    </header>
);

function toEnvironmentLabel(environment: string) {
    return `${environment.charAt(0).toUpperCase()}${environment.slice(1).toLowerCase()}`;
}
