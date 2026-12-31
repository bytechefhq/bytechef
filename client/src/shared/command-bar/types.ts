import {type PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {type EditionType} from '@/shared/stores/useApplicationInfoStore';
import {type LucideIcon} from 'lucide-react';
import {type NavigateFunction} from 'react-router-dom';

import {type ShortcutI} from './shortcuts';

export const COMMAND_INTENT_KEYS = {
    connectionCreate: 'connection.create',
    dataTableCreate: 'dataTable.create',
    knowledgeBaseCreate: 'knowledgeBase.create',
    projectCreate: 'project.create',
} as const;

export type CommandIntentKeyType = (typeof COMMAND_INTENT_KEYS)[keyof typeof COMMAND_INTENT_KEYS];

export type ReplayableCommandActionType =
    {key: CommandIntentKeyType; payload?: unknown; type: 'intent'} | {to: string; type: 'navigate'};

export type CommandActionType =
    ReplayableCommandActionType | {run: (runContext: CommandRunContextI) => Promise<void> | void; type: 'callback'};

export interface CommandContextI {
    assetFileEnabled?: boolean;
    edition: EditionType | undefined;
    environmentId?: number;
    isFeatureEnabled: (featureFlag: string) => boolean;
    knowledgeBaseEnabled: boolean;
    pathname: string;
    platformMode: PlatformType;
    tenantAdmin?: boolean;
    workspaceId?: number;
}

export interface CommandRunContextI {
    command: ActionCommandI;
    context: CommandContextI;
    navigate: NavigateFunction;
}

export interface CommandChildrenI {
    minQueryLength?: number;
    placeholder: string;
    resolve: (query: string, signal: AbortSignal) => Promise<CommandType[]>;
}

interface CommandBaseI {
    group?: string;
    icon?: LucideIcon;
    id: string;
    keywords?: string[];
    subtitle?: string;
    title: string;
    when?: (context: CommandContextI) => boolean;
}

export interface ActionCommandI extends CommandBaseI {
    actions: CommandActionType[];
    children?: never;
    shortcut?: ShortcutI;
}

export interface ParentCommandI extends CommandBaseI {
    actions?: never;
    children: CommandChildrenI;
}

export type CommandType = ActionCommandI | ParentCommandI;

export interface CommandSourceI {
    getCommands: (context: CommandContextI) => CommandType[];
    id: string;
    search?: (query: string, signal: AbortSignal, context: CommandContextI) => Promise<CommandType[]>;
}

export interface RecentCommandI {
    actions: ReplayableCommandActionType[];
    id: string;
    title: string;
}
