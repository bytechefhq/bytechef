import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {BuildingRuleScope, useBuildingRuleGroupsQuery} from '@/shared/middleware/graphql';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';
import {useState} from 'react';

import BuildingRuleSection from './BuildingRuleSection';

interface BuildingRuleProjectSectionProps {
    workspaceId: string;
}

const BuildingRuleProjectSection = ({workspaceId}: BuildingRuleProjectSectionProps) => {
    const [projectId, setProjectId] = useState<string>('');

    const {data: projects} = useGetWorkspaceProjectsQuery({id: +workspaceId, includeAllFields: false});

    const {data} = useBuildingRuleGroupsQuery({projectId, workspaceId}, {enabled: !!projectId});

    const group = projectId
        ? data?.buildingRuleGroups.find((buildingRuleGroup) => buildingRuleGroup.scope === BuildingRuleScope.Project)
        : undefined;

    return (
        <BuildingRuleSection
            actions={
                <Select onValueChange={setProjectId} value={projectId}>
                    <SelectTrigger aria-label="Project" className="w-64">
                        <SelectValue placeholder={projects?.length === 0 ? 'No projects yet' : 'Select a project'} />
                    </SelectTrigger>

                    <SelectContent>
                        {projects?.map((project) => (
                            <SelectItem key={project.id} value={String(project.id)}>
                                {project.name}
                            </SelectItem>
                        ))}
                    </SelectContent>
                </Select>
            }
            description="For everybody who builds in the project. People who can change its settings can change them."
            group={group}
            key={projectId}
            projectId={projectId}
            scope={BuildingRuleScope.Project}
            title="Project"
        />
    );
};

export default BuildingRuleProjectSection;
