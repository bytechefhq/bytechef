import Button from '@/components/Button/Button';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {FormDisplayConditionsProvider} from '@/pages/platform/workflow-editor/components/properties/FormDisplayConditionsContext';
import Property from '@/pages/platform/workflow-editor/components/properties/Property';
import {GetClusterElementParameterDisplayConditions200Response} from '@/shared/middleware/platform/configuration';
import {PropertyAllType} from '@/shared/types';
import {UseQueryResult} from '@tanstack/react-query';
import {ChevronRightIcon} from 'lucide-react';
import {useEffect, useState} from 'react';
import {Control, FieldValues, FormState} from 'react-hook-form';
import {twMerge} from 'tailwind-merge';

import useNodeIssueParameterNames from '../../hooks/useNodeIssueParameterNames';
import useWorkflowNodeDetailsPanelStore from '../../stores/useWorkflowNodeDetailsPanelStore';

interface PropertiesProps<T extends FieldValues = FieldValues> {
    control?: Control<T>;
    controlPath?: string;
    displayConditionsQuery?: UseQueryResult<GetClusterElementParameterDisplayConditions200Response, Error>;
    /**
     * Evaluated display conditions for FORM mode, where there is no workflow node to read them off. Undefined
     * while unevaluated or unsupported, which keeps every conditional property visible — see Property.tsx.
     */
    formDisplayConditions?: Record<string, boolean>;
    customClassName?: string;
    hideFromAi?: boolean;
    onAdvancedPropertiesOpenChange?: (open: boolean) => void;
    operationName?: string;
    formState?: FormState<FieldValues>;
    path?: string;
    properties: Array<PropertyAllType>;
    toolsMode?: boolean;
}

const Properties = <T extends FieldValues = FieldValues>({
    control,
    controlPath,
    customClassName,
    displayConditionsQuery,
    formDisplayConditions,
    formState,
    hideFromAi,
    onAdvancedPropertiesOpenChange,
    operationName,
    path,
    properties,
    toolsMode,
}: PropertiesProps<T>) => {
    const [advancedPropertiesOpen, setAdvancedPropertiesOpen] = useState(false);

    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);

    const issueParameterNames = useNodeIssueParameterNames(
        control ? undefined : currentNode?.workflowNodeName,
        currentNode?.parameters
    );

    const advancedProperties = properties.filter((property) => {
        const {advancedOption, hidden, name} = property;

        if (!name || !advancedOption) {
            return false;
        }

        if (!control && hidden) {
            return false;
        }

        return true;
    });

    const simpleProperties = properties.filter((property) => {
        const {advancedOption, hidden, name} = property;

        if (!name || advancedOption) {
            return false;
        }

        if (!control && hidden) {
            return false;
        }

        return true;
    });

    const advancedPropertyHasIssue = advancedProperties.some((property) => issueParameterNames.has(property.name!));

    const handleAdvancedPropertiesOpenChange = (open: boolean) => {
        setAdvancedPropertiesOpen(open);

        onAdvancedPropertiesOpenChange?.(open);
    };

    useEffect(() => {
        if (advancedPropertyHasIssue) {
            setAdvancedPropertiesOpen(true);

            onAdvancedPropertiesOpenChange?.(true);
        }
    }, [advancedPropertyHasIssue, onAdvancedPropertiesOpenChange]);

    return (
        <FormDisplayConditionsProvider value={formDisplayConditions}>
            <ul
                className={twMerge('space-y-4', customClassName)}
                key={`${currentNode?.workflowNodeName}_${currentNode?.operationName}_properties`}
            >
                {simpleProperties.map((property, index) => (
                    <Property
                        control={control as Control<FieldValues>}
                        controlPath={controlPath}
                        displayConditionsQuery={displayConditionsQuery}
                        formState={formState}
                        hideFromAi={hideFromAi}
                        key={`${currentNode?.workflowNodeName}_${currentNode?.operationName}_${property.name}_${index}`}
                        operationName={operationName}
                        path={path}
                        property={property}
                        toolsMode={toolsMode}
                    />
                ))}
            </ul>

            {!!advancedProperties.length && (
                <Collapsible
                    className={twMerge('group mt-2 flex w-full flex-col justify-center', customClassName)}
                    onOpenChange={handleAdvancedPropertiesOpenChange}
                    open={advancedPropertiesOpen}
                >
                    <CollapsibleTrigger asChild>
                        <Button variant="outline">
                            <span>Show Advanced Properties</span>

                            <ChevronRightIcon className="size-4 transition-all group-data-[state=open]:rotate-90" />
                        </Button>
                    </CollapsibleTrigger>

                    <CollapsibleContent>
                        <ul className="space-y-4 pt-4" key={`${currentNode?.operationName}_advancedProperties`}>
                            {advancedProperties.map((property, index) => (
                                <Property
                                    control={control as Control<FieldValues>}
                                    controlPath={controlPath}
                                    displayConditionsQuery={displayConditionsQuery}
                                    formState={formState}
                                    hideFromAi={hideFromAi}
                                    key={`${property.name}_${currentNode?.operationName}_${index}`}
                                    operationName={operationName}
                                    path={path}
                                    property={property}
                                    toolsMode={toolsMode}
                                />
                            ))}
                        </ul>
                    </CollapsibleContent>
                </Collapsible>
            )}
        </FormDisplayConditionsProvider>
    );
};

export default Properties;
