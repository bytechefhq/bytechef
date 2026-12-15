import CopyButton from '@/components/CopyButton/CopyButton';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import TruncatedText from '@/shared/components/TruncatedText';
import {TYPE_ICONS} from '@/shared/typeIcons';
import {PropertyAllType} from '@/shared/types';
import {InfoIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {resolveArrayIndexTemplate} from '../utils/dataPillArrayIndex';
import getNestedObject from '../utils/getNestedObject';

interface PropertyFieldProps {
    label: string;
    property: PropertyAllType;
    parentPath?: string;
    /* eslint-disable  @typescript-eslint/no-explicit-any */
    sampleOutput: any;
    showCopyButton?: boolean;
    valueToCopy?: string;
    workflowNodeName: string;
}

const PropertyField = ({
    label = '[index]',
    parentPath,
    property,
    sampleOutput,
    showCopyButton = true,
    valueToCopy,
    workflowNodeName,
}: PropertyFieldProps) => {
    const selector = `${parentPath ? parentPath + '.' : ''}${property.name || '[index]'}`.replace('/', '.');

    let sampleValue;

    if (property.type === 'ARRAY' && !property.name && !parentPath) {
        sampleValue = sampleOutput;
    } else if (typeof sampleOutput === 'object') {
        sampleValue = getNestedObject(sampleOutput, selector);
    } else {
        sampleValue = sampleOutput;
    }

    const dataPillPath = resolveArrayIndexTemplate(`${workflowNodeName}.${selector}`);

    valueToCopy = valueToCopy || `$\{${dataPillPath}}`;

    return (
        <div className="group inline-flex w-full items-center justify-between rounded-md p-1 text-sm hover:bg-surface-neutral-primary-hover">
            <div className="flex w-11/12 items-center gap-2">
                <span title={property.type}>{TYPE_ICONS[property.type as keyof typeof TYPE_ICONS]}</span>

                <span>{label}</span>

                {sampleValue !== undefined && typeof sampleValue !== 'object' && (
                    <TruncatedText
                        className="min-w-0 flex-1 text-xs text-content-neutral-secondary"
                        text={String(sampleValue)}
                    />
                )}
            </div>

            <div className="flex items-center">
                {showCopyButton && (
                    <CopyButton
                        aria-label="Copy data pill"
                        className="invisible mx-1 group-hover:visible"
                        iconClassName="text-content-neutral-secondary"
                        size="iconXs"
                        value={valueToCopy}
                        variant="ghost"
                    />
                )}

                <Tooltip>
                    <TooltipTrigger>
                        <div
                            className={twMerge(
                                'cursor-auto rounded-md p-0.5',
                                property.description && 'cursor-pointer hover:bg-surface-neutral-tertiary'
                            )}
                        >
                            <InfoIcon
                                className={twMerge(
                                    'invisible size-4 text-content-neutral-secondary',
                                    property.description && 'group-hover:visible'
                                )}
                            />
                        </div>
                    </TooltipTrigger>

                    {property.description && (
                        <TooltipContent className="mr-2 max-w-72 break-normal whitespace-normal">
                            <span className="block">{property.description}</span>
                        </TooltipContent>
                    )}
                </Tooltip>
            </div>
        </div>
    );
};

export default PropertyField;
