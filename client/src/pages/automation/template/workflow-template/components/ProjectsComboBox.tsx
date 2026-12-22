import ComboBox, {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {Project} from '@/shared/middleware/automation/configuration';
import {useGetWorkspaceProjectsQuery} from '@/shared/queries/automation/projects.queries';

const ProjectLabel = ({project}: {project: Project}) => (
    <div className="flex items-center">
        <span className="mr-1">{project.name}</span>

        <span className="text-xs text-content-neutral-secondary">
            {project?.tags?.map((tag) => tag.name).join(', ')}
        </span>
    </div>
);

interface ProjectsComboBoxProps {
    disabled?: boolean;
    onChange: (item?: ComboBoxItemType) => void;
    value?: number;
}

const ProjectsComboBox = ({disabled, onChange, value}: ProjectsComboBoxProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: projects} = useGetWorkspaceProjectsQuery({
        id: currentWorkspaceId!,
        includeAllFields: false,
    });

    return projects ? (
        <ComboBox
            disabled={disabled}
            emptyMessage="No projects found. Create a project first."
            items={projects.map(
                (project) =>
                    ({
                        label: <ProjectLabel project={project} />,
                        name: project.name,
                        value: project.id,
                    }) as ComboBoxItemType
            )}
            name="projectId"
            onChange={onChange}
            value={value}
        />
    ) : (
        <>Loading...</>
    );
};

export default ProjectsComboBox;
