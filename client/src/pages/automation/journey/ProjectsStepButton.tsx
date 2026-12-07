import Button from '@/components/Button/Button';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {Project} from '@/shared/middleware/automation/configuration';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

interface ProjectsStepButtonProps {
    nextProject?: Project;
    onClick?: () => void;
    size?: 'default' | 'sm';
}

/*
 * Sends the user to where the project steps happen: straight into the editor of the one project they can publish,
 * otherwise to the project list. Both only exist in Development, so other environments switch first.
 */
const ProjectsStepButton = ({nextProject, onClick, size = 'default'}: ProjectsStepButtonProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const navigateInEnvironment = useNavigateInEnvironment();

    const nextProjectWorkflowId = nextProject?.projectWorkflowIds?.[0];

    const isDevelopment = currentEnvironmentId === DEVELOPMENT_ENVIRONMENT;

    const environmentSuffix = isDevelopment ? '' : ' in Development';

    const openInDevelopment = (path: string) => {
        onClick?.();

        navigateInEnvironment(DEVELOPMENT_ENVIRONMENT, path);
    };

    if (nextProject && nextProjectWorkflowId !== undefined) {
        return (
            <Button
                label={`Open ${nextProject.name}${environmentSuffix}`}
                onClick={() =>
                    openInDevelopment(
                        `/automation/projects/${nextProject.id}/project-workflows/${nextProjectWorkflowId}`
                    )
                }
                size={size}
            />
        );
    }

    return (
        <Button
            label={`Go to Projects${environmentSuffix}`}
            onClick={() => openInDevelopment('/automation/projects')}
            size={size}
        />
    );
};

export default ProjectsStepButton;
