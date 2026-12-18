import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';

import ComponentVisibilityTab from './components/ComponentVisibilityTab';

const ComponentPoliciesTab = () => {
    return (
        <Tabs className="size-full" defaultValue="component-visibility">
            <TabsList className="mx-6 mb-2">
                <TabsTrigger value="component-visibility">Component Visibility</TabsTrigger>
            </TabsList>

            <TabsContent className="flex flex-col" value="component-visibility">
                <ComponentVisibilityTab />
            </TabsContent>
        </Tabs>
    );
};

export default ComponentPoliciesTab;
