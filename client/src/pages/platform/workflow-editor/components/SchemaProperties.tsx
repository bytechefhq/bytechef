import {PropertyAllType} from '@/shared/types';

import PropertyField from './PropertyField';

interface SchemaPropertiesProps {
    parentPath?: string;
    properties: Array<PropertyAllType>;
    sampleOutput: object;
    showCopyButton?: boolean;
    workflowNodeName: string;
}

const SchemaProperties = ({
    parentPath,
    properties,
    sampleOutput,
    showCopyButton,
    workflowNodeName,
}: SchemaPropertiesProps) => (
    <ul className="ml-2">
        {properties.map((property, index) => {
            const {items, name, properties} = property;

            const path = `${parentPath ? parentPath + (name ? '.' : '') : ''}${name || '[index]'}`;

            return (
                <li className="flex flex-col" key={`${name}_${index}`}>
                    <PropertyField
                        label={name!}
                        parentPath={parentPath}
                        property={property}
                        sampleOutput={sampleOutput}
                        showCopyButton={showCopyButton}
                        workflowNodeName={workflowNodeName}
                    />

                    {properties && !!properties.length && (
                        <div className="ml-3 flex flex-col overflow-y-auto border-l border-l-border/50 pl-1" key={name}>
                            <SchemaProperties
                                parentPath={path}
                                properties={properties}
                                sampleOutput={sampleOutput}
                                showCopyButton={showCopyButton}
                                workflowNodeName={workflowNodeName}
                            />
                        </div>
                    )}

                    {items && !!items.length && (
                        <div className="ml-3 flex flex-col overflow-y-auto border-l border-l-border/50 pl-1" key={name}>
                            <SchemaProperties
                                parentPath={path}
                                properties={items}
                                sampleOutput={sampleOutput}
                                showCopyButton={showCopyButton}
                                workflowNodeName={workflowNodeName}
                            />
                        </div>
                    )}
                </li>
            );
        })}
    </ul>
);

export default SchemaProperties;
