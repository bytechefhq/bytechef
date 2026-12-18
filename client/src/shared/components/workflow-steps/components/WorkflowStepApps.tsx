import {ComponentIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';

import {type ComponentDefinitionsByNameType} from '../types';
import {type WorkflowStepAppI} from '../utils/workflowSteps';

const APP_ICON_SPACE = 24;
/** The card's borders and padding, and the space that lines the icons up with the step's title. */
const RESERVED_SPACE = 56;

interface WorkflowStepAppsProps {
    apps: WorkflowStepAppI[];
    componentDefinitionsByName: ComponentDefinitionsByNameType;
    stepWidth: number;
}

/** The apps an agent works with, on one line: those without a place are counted. */
const WorkflowStepApps = ({apps, componentDefinitionsByName, stepWidth}: WorkflowStepAppsProps) => {
    const placeCount = Math.floor((stepWidth - RESERVED_SPACE) / APP_ICON_SPACE);

    const shownApps = apps.length > placeCount ? apps.slice(0, placeCount - 1) : apps;
    const hiddenApps = apps.slice(shownApps.length);

    return (
        <ul aria-label="Uses" className="flex items-center gap-2 pl-7.5">
            {shownApps.map(({componentName, label}) => {
                const icon = componentDefinitionsByName[componentName]?.icon;

                return (
                    <li className="flex-none" key={componentName}>
                        {icon ? (
                            <InlineSVG
                                aria-hidden="true"
                                className="size-4"
                                loader={<ComponentIcon className="size-4 text-content-neutral-secondary" />}
                                src={icon}
                                title={null}
                            />
                        ) : (
                            <ComponentIcon aria-hidden="true" className="size-4 text-content-neutral-secondary" />
                        )}

                        <span className="sr-only">{label}</span>
                    </li>
                );
            })}

            {hiddenApps.length > 0 && (
                <li className="flex-none text-xs text-content-neutral-secondary tabular-nums">
                    <span aria-hidden="true">{`+${hiddenApps.length}`}</span>

                    <span className="sr-only">{hiddenApps.map(({label}) => label).join(', ')}</span>
                </li>
            )}
        </ul>
    );
};

export default WorkflowStepApps;
