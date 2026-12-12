import Button from '@/components/Button/Button';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import {A2aServer} from '@/shared/middleware/graphql';
import {NetworkIcon, PlusIcon} from 'lucide-react';
import {useState} from 'react';

import A2aServerConnect from './A2aServerConnect';
import A2aServerWorkflowDialog from './A2aServerWorkflowDialog';
import A2aProjectList from './a2a-project-list/A2aProjectList';

interface A2aServerSheetProps {
    a2aServer: A2aServer;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const A2aServerSheet = ({a2aServer, onOpenChange, open}: A2aServerSheetProps) => {
    const [activeTab, setActiveTab] = useState('projects');
    const [addProjectDialogOpen, setAddProjectDialogOpen] = useState(false);

    return (
        <ListItemDetailsSheet
            icon={<NetworkIcon className="shrink-0" />}
            onOpenChange={onOpenChange}
            open={open}
            title={a2aServer.name}
        >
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
        </ListItemDetailsSheet>
    );
};

export default A2aServerSheet;
