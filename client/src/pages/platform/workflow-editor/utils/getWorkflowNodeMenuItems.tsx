import {COMMAND_SHORTCUTS} from '@/shared/command-bar/commandShortcuts';
import {formatShortcut, isMacPlatform} from '@/shared/command-bar/shortcuts';
import {NodeDataType} from '@/shared/types';
import {
    ArrowLeftRightIcon,
    BanIcon,
    ClipboardPlusIcon,
    CopyIcon,
    InfoIcon,
    PlayIcon,
    RefreshCcwIcon,
    ScissorsIcon,
    TextCursorInputIcon,
    Trash2Icon,
} from 'lucide-react';
import {ReactNode} from 'react';

export type WorkflowNodeMenuItemType =
    | {type: 'separator'; key: string}
    | {
          icon: ReactNode;
          key: string;
          label: ReactNode;
          onSelect: () => void;
          shortcut?: string;
          type: 'item';
          variant?: 'default' | 'destructive';
      };

interface GetWorkflowNodeMenuItemsProps {
    canPaste: boolean;
    copiedNode: NodeDataType | undefined;
    data: NodeDataType;
    hasSavedPosition: boolean;
    onCopy?: () => void;
    onCut?: () => void;
    onDelete: () => void;
    onInfo?: () => void;
    onPaste?: () => void;
    onRename: () => void;
    onResetPosition: () => void;
    onSwitch: () => void;
    onToggleDisabled?: () => void;
    showCopyAction: boolean;
    showCutAction: boolean;
    showDeleteAction: boolean;
    showDisableAction: boolean;
    showInfoAction: boolean;
    showRenameAction: boolean;
    showReplaceAction: boolean;
    showShortcuts: boolean;
}

type NodeActionShortcutsType = Partial<Record<'copy' | 'cut' | 'delete' | 'paste' | 'toggleDisabled', string>>;

function getNodeActionShortcuts(data: NodeDataType): NodeActionShortcutsType {
    const isMac = isMacPlatform();

    const deleteShortcut = formatShortcut(COMMAND_SHORTCUTS['workflowEditor.node.delete'], isMac);

    if (data.clusterElementType) {
        return {delete: deleteShortcut};
    }

    return {
        copy: formatShortcut(COMMAND_SHORTCUTS['workflowEditor.node.copy'], isMac),
        cut: formatShortcut(COMMAND_SHORTCUTS['workflowEditor.node.cut'], isMac),
        delete: deleteShortcut,
        paste: formatShortcut(COMMAND_SHORTCUTS['workflowEditor.node.paste'], isMac),
        toggleDisabled: formatShortcut(COMMAND_SHORTCUTS['workflowEditor.node.toggleDisabled'], isMac),
    };
}

function getPasteMenuLabel(copiedNode: NodeDataType): ReactNode {
    const copiedNodeLabel = copiedNode.label ?? copiedNode.componentName ?? 'Node';

    return (
        <div className="flex w-full min-w-0 flex-col items-start gap-1">
            <div className="flex w-full items-center gap-2 self-stretch text-content-neutral-primary">
                <ClipboardPlusIcon className="size-4 shrink-0" />

                <span>Paste After</span>
            </div>

            <div className="flex w-full items-center gap-2 text-content-neutral-secondary">
                <span className="flex size-4 shrink-0 items-center justify-center overflow-hidden [&>svg]:size-4">
                    {copiedNode.icon ?? null}
                </span>

                <span
                    className="line-clamp-1 flex-1 text-xs font-normal"
                    title={`${copiedNodeLabel}${copiedNode.workflowNodeName ? ` (${copiedNode.workflowNodeName})` : ''}`}
                >
                    {copiedNodeLabel}

                    {copiedNode.workflowNodeName ? ` (${copiedNode.workflowNodeName})` : null}
                </span>
            </div>
        </div>
    );
}

export function getWorkflowNodeMenuItems({
    canPaste,
    copiedNode,
    data,
    hasSavedPosition,
    onCopy,
    onCut,
    onDelete,
    onInfo,
    onPaste,
    onRename,
    onResetPosition,
    onSwitch,
    onToggleDisabled,
    showCopyAction,
    showCutAction,
    showDeleteAction,
    showDisableAction,
    showInfoAction,
    showRenameAction,
    showReplaceAction,
    showShortcuts,
}: GetWorkflowNodeMenuItemsProps): WorkflowNodeMenuItemType[] {
    const menuItems: WorkflowNodeMenuItemType[] = [];
    const shortcuts = showShortcuts ? getNodeActionShortcuts(data) : {};

    if (data.trigger) {
        menuItems.push({
            icon: <ArrowLeftRightIcon className="size-4 shrink-0" />,
            key: 'replace',
            label: 'Replace',
            onSelect: onSwitch,
            type: 'item',
        });

        menuItems.push({
            icon: <TextCursorInputIcon className="size-4 shrink-0" />,
            key: 'rename',
            label: 'Rename',
            onSelect: onRename,
            type: 'item',
        });

        if (showDisableAction && onToggleDisabled) {
            menuItems.push({
                icon: data.disabled ? (
                    <PlayIcon className="size-4 shrink-0" />
                ) : (
                    <BanIcon className="size-4 shrink-0" />
                ),
                key: 'toggle-disabled',
                label: data.disabled ? 'Enable' : 'Disable',
                onSelect: onToggleDisabled,
                shortcut: shortcuts.toggleDisabled,
                type: 'item',
            });
        }

        if (showInfoAction && onInfo) {
            menuItems.push({
                icon: <InfoIcon className="size-4 shrink-0" />,
                key: 'info',
                label: 'Info',
                onSelect: onInfo,
                type: 'item',
            });
        }

        if (showDeleteAction) {
            menuItems.push(
                {key: 'separator-delete', type: 'separator'},
                {
                    icon: <Trash2Icon className="size-4 shrink-0" />,
                    key: 'delete',
                    label: 'Delete',
                    onSelect: onDelete,
                    shortcut: shortcuts.delete,
                    type: 'item',
                    variant: 'destructive',
                }
            );
        }

        return menuItems;
    }

    if (showCutAction && onCut) {
        menuItems.push({
            icon: <ScissorsIcon className="size-4 shrink-0" />,
            key: 'cut',
            label: 'Cut',
            onSelect: onCut,
            shortcut: shortcuts.cut,
            type: 'item',
        });
    }

    if (showReplaceAction) {
        menuItems.push({
            icon: <ArrowLeftRightIcon className="size-4 shrink-0" />,
            key: 'replace',
            label: 'Replace',
            onSelect: onSwitch,
            type: 'item',
        });
    }

    if (showCopyAction && onCopy) {
        menuItems.push({
            icon: <CopyIcon className="size-4 shrink-0" />,
            key: 'copy',
            label: 'Copy',
            onSelect: onCopy,
            shortcut: shortcuts.copy,
            type: 'item',
        });
    }

    if (showCopyAction && canPaste && copiedNode && onPaste) {
        menuItems.push({
            icon: null,
            key: 'paste',
            label: getPasteMenuLabel(copiedNode),
            onSelect: onPaste,
            shortcut: shortcuts.paste,
            type: 'item',
        });
    }

    const canRename = showRenameAction && !data.isNestedClusterRoot;
    const canToggleDisabled = showDisableAction && !!onToggleDisabled;

    const hasFirstGroup = showCutAction || showReplaceAction || showCopyAction || canPaste;
    const hasSecondGroup = canRename || canToggleDisabled || hasSavedPosition || showInfoAction;

    if (hasFirstGroup && hasSecondGroup) {
        menuItems.push({key: 'separator-actions', type: 'separator'});
    }

    if (canRename) {
        menuItems.push({
            icon: <TextCursorInputIcon className="size-4 shrink-0" />,
            key: 'rename',
            label: 'Rename',
            onSelect: onRename,
            type: 'item',
        });
    }

    if (showDisableAction && onToggleDisabled) {
        menuItems.push({
            icon: data.disabled ? <PlayIcon className="size-4 shrink-0" /> : <BanIcon className="size-4 shrink-0" />,
            key: 'toggle-disabled',
            label: data.disabled ? 'Enable' : 'Disable',
            onSelect: onToggleDisabled,
            shortcut: shortcuts.toggleDisabled,
            type: 'item',
        });
    }

    if (hasSavedPosition) {
        menuItems.push({
            icon: <RefreshCcwIcon className="size-4 shrink-0" />,
            key: 'reset-position',
            label: 'Reset position',
            onSelect: onResetPosition,
            type: 'item',
        });
    }

    if (showInfoAction && onInfo) {
        menuItems.push({
            icon: <InfoIcon className="size-4 shrink-0" />,
            key: 'info',
            label: 'Info',
            onSelect: onInfo,
            type: 'item',
        });
    }

    if (showDeleteAction) {
        menuItems.push({key: 'separator-delete', type: 'separator'});

        menuItems.push({
            icon: <Trash2Icon className="size-4 shrink-0" />,
            key: 'delete',
            label: 'Delete',
            onSelect: onDelete,
            shortcut: shortcuts.delete,
            type: 'item',
            variant: 'destructive',
        });
    }

    return menuItems;
}
