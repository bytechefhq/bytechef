import Button from '@/components/Button/Button';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {A2aServer} from '@/shared/middleware/graphql';
import {PlusIcon} from 'lucide-react';
import {useState} from 'react';

import A2aServerConnect from './A2aServerConnect';
import A2aServerWorkflowDialog from './A2aServerWorkflowDialog';
import A2aProjectList from './a2a-project-list/A2aProjectList';

interface A2aServerTabsProps {
    a2aServer: A2aServer;
}

const A2aServerTabs = ({a2aServer}: A2aServerTabsProps) => {
    const [activeTab, setActiveTab] = useState('projects');
    const [addProjectDialogOpen, setAddProjectDialogOpen] = useState(false);

    return (
        <>
            <Tabs className="flex-1" onValueChange={setActiveTab} value={activeTab}>
                <div className="flex items-center justify-between">
                    <TabsList>
                        <TabsTrigger value="projects">Workflow Skills</TabsTrigger>

                        <TabsTrigger value="connect">Connect</TabsTrigger>
                    </TabsList>

                    {activeTab === 'projects' && (
                        <Button
                            icon={<PlusIcon />}
                            label="Add Workflows"
                            onClick={() => setAddProjectDialogOpen(true)}
                            size="sm"
                            variant="secondary"
                        />
                    )}
                </div>

                <TabsContent className="pt-2" value="projects">
                    <A2aProjectList a2aServer={a2aServer} />
                </TabsContent>

                <TabsContent className="max-w-(--breakpoint-lg) pt-3" value="connect">
                    <A2aServerConnect a2aServer={a2aServer} />
                </TabsContent>
            </Tabs>

            <A2aServerWorkflowDialog
                a2aServer={a2aServer}
                onOpenChange={setAddProjectDialogOpen}
                open={addProjectDialogOpen}
            />
        </>
    );
};

export default A2aServerTabs;
