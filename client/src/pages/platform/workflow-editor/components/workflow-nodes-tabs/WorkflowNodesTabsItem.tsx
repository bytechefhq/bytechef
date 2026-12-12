import Badge from '@/components/Badge/Badge';
import BetaBadge from '@/shared/components/BetaBadge';
import {
    ClusterElementDefinitionBasic,
    ComponentDefinitionBasic,
    TaskDispatcherDefinition,
} from '@/shared/middleware/platform/configuration';
import {handleActivationKeyDown} from '@/shared/util/keyboard-utils';
import {paintMonochromeSvgWithCurrentColor} from '@/shared/util/svg-utils';
import {ComponentIcon} from 'lucide-react';
import {HTMLAttributes, MouseEvent, useEffect, useRef, useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

import {
    CANVAS_DRAG_DATA_TYPE,
    TRIGGER_DRAG_DATA_TYPE,
    getClusterElementTypeDragDataType,
} from '../../utils/canvasDragData';

const BETA_COMPONENT_NAMES = ['dataStream'];

interface DragEventI<T = Element> extends MouseEvent<T, DragEventInit> {
    dataTransfer: DataTransfer;
}

interface WorkflowNodesTabsItemProps extends HTMLAttributes<HTMLLIElement> {
    handleClick?: () => void;
    node: (ComponentDefinitionBasic | TaskDispatcherDefinition | ClusterElementDefinitionBasic) & {
        clusterElement?: boolean;
        taskDispatcher: boolean;
        trigger: boolean;
    };
    selected?: boolean;
}

const WorkflowNodesTabsItem = ({draggable, handleClick, node, selected}: WorkflowNodesTabsItemProps) => {
    const [isVisible, setIsVisible] = useState(false);
    const ref = useRef<HTMLLIElement>(null);
    const iconRef = useRef<HTMLSpanElement>(null);

    let nodeName = node.name;

    if (node.trigger) {
        nodeName = `${node.name}--trigger`;
    }

    if (node.taskDispatcher) {
        nodeName = `${node.name}--taskDispatcher'`;
    }

    const onDragStart = (event: DragEventI) => {
        event.dataTransfer.setData(CANVAS_DRAG_DATA_TYPE, nodeName);

        if (node.trigger) {
            event.dataTransfer.setData(TRIGGER_DRAG_DATA_TYPE, nodeName);
        }

        const clusterElementsCount = 'clusterElementsCount' in node ? node.clusterElementsCount : undefined;

        for (const [clusterElementTypeName, count] of Object.entries(clusterElementsCount ?? {})) {
            if (count > 0) {
                event.dataTransfer.setData(getClusterElementTypeDragDataType(clusterElementTypeName), nodeName);
            }
        }

        event.dataTransfer.effectAllowed = 'move';

        if (iconRef.current) {
            const nodeContainer = document.createElement('div');

            nodeContainer.className =
                'flex size-14 items-center justify-center rounded-lg border-2 border-stroke-neutral-secondary bg-surface-neutral-primary absolute left-[-1000px] top-[-1000px]';

            const iconClone = iconRef.current.cloneNode(true) as HTMLElement;

            iconClone.className = 'm-0 size-7';

            const svgElement = iconClone.querySelector('svg');

            if (svgElement) {
                svgElement.setAttribute('class', 'block size-full');
            }

            nodeContainer.appendChild(iconClone);
            document.body.appendChild(nodeContainer);
            event.dataTransfer.setDragImage(nodeContainer, 28, 28);

            requestAnimationFrame(() => {
                if (nodeContainer.parentNode) {
                    document.body.removeChild(nodeContainer);
                }
            });
        }
    };

    useEffect(() => {
        const observer = new IntersectionObserver(
            ([entry]) => {
                if (entry.isIntersecting) {
                    setIsVisible(true);
                    observer.disconnect();
                }
            },
            {
                rootMargin: '50px',
                threshold: 0.1,
            }
        );

        if (ref.current) {
            observer.observe(ref.current);
        }

        return () => observer.disconnect();
    }, []);

    return (
        <li
            className={twMerge(
                'flex h-16 cursor-pointer items-center rounded-md border-2 border-transparent bg-surface-neutral-primary px-2 py-1 hover:border-stroke-brand-secondary',
                selected && 'border-blue-500 hover:bg-surface-neutral-primary'
            )}
            draggable={draggable}
            id={node?.title}
            onClick={(event) => {
                if (handleClick) {
                    handleClick();
                }

                event.stopPropagation();
            }}
            onDragStart={(event) => onDragStart(event)}
            onKeyDown={handleActivationKeyDown}
            ref={ref}
            tabIndex={0}
        >
            <span className="mr-2 flex-none" ref={iconRef}>
                {node.icon ? (
                    isVisible ? (
                        <InlineSVG
                            cacheRequests={true}
                            className="size-7"
                            loader={<ComponentIcon className="size-7" />}
                            preProcessor={paintMonochromeSvgWithCurrentColor}
                            src={node.icon}
                            title={node.title}
                        />
                    ) : (
                        <ComponentIcon className="size-7" />
                    )
                ) : (
                    <ComponentIcon className="size-7" />
                )}
            </span>

            <div className="flex flex-col">
                <div className="flex items-center gap-2">
                    <p className="text-sm font-medium">{node?.title}</p>

                    {'deprecated' in node && node.deprecated && (
                        <Badge label="Deprecated" styleType="warning-outline" weight="semibold" />
                    )}

                    {!node.taskDispatcher && BETA_COMPONENT_NAMES.includes(node.name) && <BetaBadge />}
                </div>

                <p className="line-clamp-2 text-left text-xs text-muted-foreground">{node?.description}</p>
            </div>
        </li>
    );
};

export default WorkflowNodesTabsItem;
