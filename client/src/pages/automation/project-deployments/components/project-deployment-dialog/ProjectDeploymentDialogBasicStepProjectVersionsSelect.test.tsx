import {ProjectStatus} from '@/shared/middleware/automation/configuration';
import {useGetProjectVersionsQuery} from '@/shared/queries/automation/projectVersions.queries';
import {render, screen} from '@/shared/util/test-utils';
import {Mock, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentDialogBasicStepProjectVersionsSelect from './ProjectDeploymentDialogBasicStepProjectVersionsSelect';

vi.mock('@/shared/queries/automation/projectVersions.queries', () => ({
    useGetProjectVersionsQuery: vi.fn(),
}));

const loadErrorMessage = 'Could not load the project versions. Try again later.';

const noPublishedVersionMessage = 'This project has no published version yet. Publish it first.';

describe('ProjectDeploymentDialogBasicStepProjectVersionsSelect', () => {
    it('should explain that the project has no published version', () => {
        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [{status: ProjectStatus.Draft, version: 1}],
            isPending: false,
        });

        render(<ProjectDeploymentDialogBasicStepProjectVersionsSelect onChange={vi.fn()} projectId={1} />);

        expect(screen.getByText(noPublishedVersionMessage)).toBeInTheDocument();
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
    });

    it('should show the version select when the project has a published version', () => {
        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [
                {status: ProjectStatus.Published, version: 1},
                {status: ProjectStatus.Draft, version: 2},
            ],
            isPending: false,
        });

        render(<ProjectDeploymentDialogBasicStepProjectVersionsSelect onChange={vi.fn()} projectId={1} />);

        expect(screen.getByRole('combobox')).toBeInTheDocument();
        expect(screen.queryByText(noPublishedVersionMessage)).not.toBeInTheDocument();
    });

    it('should select the latest published version when none is selected', () => {
        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [
                {status: ProjectStatus.Published, version: 1},
                {status: ProjectStatus.Published, version: 3},
                {status: ProjectStatus.Draft, version: 4},
            ],
            isPending: false,
        });

        const onChange = vi.fn();

        render(<ProjectDeploymentDialogBasicStepProjectVersionsSelect onChange={onChange} projectId={1} />);

        expect(onChange).toHaveBeenCalledWith(3);
    });

    it('should not select a version while disabled', () => {
        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [{status: ProjectStatus.Published, version: 1}],
            isPending: false,
        });

        const onChange = vi.fn();

        render(<ProjectDeploymentDialogBasicStepProjectVersionsSelect disabled onChange={onChange} projectId={1} />);

        expect(onChange).not.toHaveBeenCalled();
        expect(screen.getByRole('combobox')).toBeDisabled();
        expect(screen.getByText('Select version')).toBeInTheDocument();
    });

    it('should keep a version that is already selected', () => {
        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [
                {status: ProjectStatus.Published, version: 1},
                {status: ProjectStatus.Published, version: 3},
            ],
            isPending: false,
        });

        const onChange = vi.fn();

        render(
            <ProjectDeploymentDialogBasicStepProjectVersionsSelect
                onChange={onChange}
                projectId={1}
                projectVersion={1}
            />
        );

        expect(onChange).not.toHaveBeenCalled();
    });

    it('should not ask to publish the project when loading the versions fails', () => {
        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: undefined,
            isError: true,
            isPending: false,
        });

        render(<ProjectDeploymentDialogBasicStepProjectVersionsSelect onChange={vi.fn()} projectId={1} />);

        expect(screen.getByText(loadErrorMessage)).toBeInTheDocument();
        expect(screen.queryByText(noPublishedVersionMessage)).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
    });

    it('should select the latest published version when none is selected', () => {
        const onChange = vi.fn();

        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [
                {status: ProjectStatus.Published, version: 1},
                {status: ProjectStatus.Published, version: 3},
                {status: ProjectStatus.Published, version: 2},
                {status: ProjectStatus.Draft, version: 4},
            ],
            isPending: false,
        });

        render(<ProjectDeploymentDialogBasicStepProjectVersionsSelect onChange={onChange} projectId={1} />);

        expect(onChange).toHaveBeenCalledWith(3);
    });

    it('should keep an already selected version', () => {
        const onChange = vi.fn();

        (useGetProjectVersionsQuery as Mock).mockReturnValue({
            data: [
                {status: ProjectStatus.Published, version: 1},
                {status: ProjectStatus.Published, version: 2},
            ],
            isPending: false,
        });

        render(
            <ProjectDeploymentDialogBasicStepProjectVersionsSelect
                onChange={onChange}
                projectId={1}
                projectVersion={1}
            />
        );

        expect(onChange).not.toHaveBeenCalled();
    });
});
