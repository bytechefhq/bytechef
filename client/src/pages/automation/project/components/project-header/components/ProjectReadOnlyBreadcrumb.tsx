import {Breadcrumb, BreadcrumbItem, BreadcrumbList, BreadcrumbSeparator} from '@/components/ui/breadcrumb';
import ProjectVersionBadge from '@/pages/automation/project/components/project-header/components/ProjectVersionBadge';
import {Project} from '@/shared/middleware/automation/configuration';

interface ProjectReadOnlyBreadcrumbProps {
    itemLabel?: string;
    project?: Project;
}

const ProjectReadOnlyBreadcrumb = ({itemLabel, project}: ProjectReadOnlyBreadcrumbProps) => (
    <Breadcrumb
        className="@container min-w-0 flex-1"
        title={[project?.name, itemLabel].filter((label) => !!label).join(' / ')}
    >
        <BreadcrumbList className="flex-nowrap">
            {project && (
                <>
                    <BreadcrumbItem className="min-w-0">
                        <span className="truncate">{project.name}</span>

                        <ProjectVersionBadge className="hidden @xs:flex" project={project} />
                    </BreadcrumbItem>

                    <BreadcrumbSeparator />
                </>
            )}

            <BreadcrumbItem className="min-w-0">
                <span aria-current="page" className="truncate font-semibold text-content-neutral-primary">
                    {itemLabel}
                </span>
            </BreadcrumbItem>
        </BreadcrumbList>
    </Breadcrumb>
);

export default ProjectReadOnlyBreadcrumb;
