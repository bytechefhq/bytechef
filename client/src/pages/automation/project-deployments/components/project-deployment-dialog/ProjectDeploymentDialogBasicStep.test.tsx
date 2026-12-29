import {Form} from '@/components/ui/form';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {useState} from 'react';
import {useForm} from 'react-hook-form';
import {afterEach, beforeAll, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentDialogBasicStep from './ProjectDeploymentDialogBasicStep';

const environmentState = vi.hoisted(() => ({currentEnvironmentId: 1}));

const projects = [
    {id: 1, name: 'Learn ByteChef by doing'},
    {id: 2, name: 'AI Agent'},
];

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: projects}),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useEnvironmentsQuery: () => ({data: undefined}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) => selector(environmentState),
}));

vi.mock('@/shared/components/EnvironmentBadge', () => ({
    default: () => null,
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialogBasicStepProjectsComboBox',
    () => ({
        default: ({
            disabled,
            onChange,
        }: {
            disabled?: boolean;
            onChange: (item: {name: string; value: number}) => void;
        }) => (
            <>
                {projects.map((project) => (
                    <button
                        disabled={disabled}
                        key={project.id}
                        onClick={() => onChange({name: project.name, value: project.id})}
                        type="button"
                    >
                        {`Choose ${project.name}`}
                    </button>
                ))}
            </>
        ),
    })
);

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialogBasicStepProjectVersionsSelect',
    () => ({
        default: ({
            disabled,
            onChange,
            projectVersion,
        }: {
            disabled?: boolean;
            onChange: (value: number) => void;
            projectVersion?: number;
        }) => (
            <>
                {projectVersion != null && <span>{`Selected V${projectVersion}`}</span>}

                <button disabled={disabled} onClick={() => onChange(2)} type="button">
                    Choose V2
                </button>
            </>
        ),
    })
);

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialogBasicStepTagsSelect',
    () => ({
        default: () => null,
    })
);

const BasicStepHarness = ({
    defaultValues = {name: ''},
    projectLocked,
}: {
    defaultValues?: Partial<ProjectDeployment>;
    projectLocked?: boolean;
}) => {
    const form = useForm<ProjectDeployment>({defaultValues});

    return (
        <Form {...form}>
            <ProjectDeploymentDialogBasicStep
                basicStepTab="new-deployment"
                changeProjectVersion={false}
                control={form.control}
                getValues={form.getValues}
                handleTabChange={vi.fn()}
                projectDeployment={undefined}
                projectLocked={projectLocked}
                setValue={form.setValue}
            />

            <button onClick={() => form.trigger()} type="button">
                Next
            </button>
        </Form>
    );
};

const ChangeVersionHarness = ({
    onDeploymentSelect,
    projectDeployments,
}: {
    onDeploymentSelect: (deployment: ProjectDeployment) => void;
    projectDeployments: ProjectDeployment[];
}) => {
    const form = useForm<ProjectDeployment>({defaultValues: {name: '', projectId: 1}});

    return (
        <Form {...form}>
            <ProjectDeploymentDialogBasicStep
                basicStepTab="change-version"
                changeProjectVersion={false}
                control={form.control}
                getValues={form.getValues}
                handleTabChange={vi.fn()}
                onDeploymentSelect={onDeploymentSelect}
                projectDeployment={undefined}
                projectDeployments={projectDeployments}
                projectDeploymentsLoading={false}
                setValue={form.setValue}
                showTabs
            />
        </Form>
    );
};

const TabsHarness = ({projectDeployments}: {projectDeployments: ProjectDeployment[]}) => {
    const [basicStepTab, setBasicStepTab] = useState<'new-deployment' | 'change-version'>('change-version');

    const form = useForm<ProjectDeployment>({defaultValues: {name: '', projectId: 1}});

    const handleTabChange = (tab: 'new-deployment' | 'change-version') => {
        setBasicStepTab(tab);

        if (tab === 'new-deployment') {
            form.reset({name: '', projectId: 1, projectVersion: undefined});
        }
    };

    return (
        <Form {...form}>
            <ProjectDeploymentDialogBasicStep
                basicStepTab={basicStepTab}
                changeProjectVersion={false}
                control={form.control}
                getValues={form.getValues}
                handleTabChange={handleTabChange}
                onDeploymentSelect={vi.fn()}
                projectDeployment={undefined}
                projectDeployments={projectDeployments}
                projectDeploymentsLoading={false}
                setValue={form.setValue}
                showTabs
            />
        </Form>
    );
};

const severalProjectDeployments = [
    {environmentId: 1, id: 7, name: 'Production', projectId: 1, projectVersion: 3},
    {environmentId: 1, id: 8, name: 'Staging', projectId: 1, projectVersion: 4},
] as ProjectDeployment[];

describe('ProjectDeploymentDialogBasicStep', () => {
    beforeAll(() => {
        Element.prototype.hasPointerCapture = vi.fn();
        Element.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        environmentState.currentEnvironmentId = 1;
    });

    it('should offer tags outside the development environment', () => {
        render(<BasicStepHarness />);

        expect(screen.getByText('Tags')).toBeInTheDocument();
    });

    it('should hide tags in the development environment', () => {
        environmentState.currentEnvironmentId = 0;

        render(<BasicStepHarness />);

        expect(screen.queryByText('Tags')).not.toBeInTheDocument();
    });

    it("should hide tags when the deployment's own environment is development", () => {
        render(<BasicStepHarness defaultValues={{environmentId: 0, name: ''}} />);

        expect(screen.queryByText('Tags')).not.toBeInTheDocument();
    });

    it('should preselect the deployment of a project that has only one', () => {
        const onDeploymentSelect = vi.fn();
        const projectDeployment = {environmentId: 1, id: 7, name: 'Production', projectId: 1, projectVersion: 3};

        render(
            <ChangeVersionHarness
                onDeploymentSelect={onDeploymentSelect}
                projectDeployments={[projectDeployment] as ProjectDeployment[]}
            />
        );

        expect(onDeploymentSelect).toHaveBeenCalledWith(projectDeployment);
        expect(screen.getByText('Production')).toBeInTheDocument();
    });

    it('should show the environment in the change version tab', () => {
        const projectDeployment = {environmentId: 1, id: 7, name: 'Production', projectId: 1, projectVersion: 3};

        render(
            <ChangeVersionHarness
                onDeploymentSelect={vi.fn()}
                projectDeployments={[projectDeployment] as ProjectDeployment[]}
            />
        );

        expect(screen.getByText('Environment')).toBeInTheDocument();
    });

    it('should name a deployment without a name after its id', () => {
        render(
            <ChangeVersionHarness
                onDeploymentSelect={vi.fn()}
                projectDeployments={[{environmentId: 1, id: 7, projectId: 1, projectVersion: 3}] as ProjectDeployment[]}
            />
        );

        expect(screen.getByText('Deployment 7')).toBeInTheDocument();
    });

    it('should leave the deployment unselected when a project has several', () => {
        const onDeploymentSelect = vi.fn();

        render(
            <ChangeVersionHarness
                onDeploymentSelect={onDeploymentSelect}
                projectDeployments={
                    [
                        {environmentId: 1, id: 7, name: 'Production', projectId: 1, projectVersion: 3},
                        {environmentId: 1, id: 8, name: 'Staging', projectId: 1, projectVersion: 4},
                    ] as ProjectDeployment[]
                }
            />
        );

        expect(onDeploymentSelect).not.toHaveBeenCalled();
        expect(screen.getByText('Select deployment')).toBeInTheDocument();
    });

    it('should offer a version only after one of several deployments is selected', async () => {
        render(<TabsHarness projectDeployments={severalProjectDeployments} />);

        expect(screen.getByRole('button', {name: 'Choose V2'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox'));
        await userEvent.click(await screen.findByRole('option', {name: 'Staging'}));

        expect(screen.getByRole('button', {name: 'Choose V2'})).toBeEnabled();
        expect(screen.getByText('Selected V4')).toBeInTheDocument();
    });

    it('should not carry the version of the new tab over to an unselected deployment', async () => {
        render(<TabsHarness projectDeployments={severalProjectDeployments} />);

        await userEvent.click(screen.getByRole('tab', {name: 'New'}));
        await userEvent.click(screen.getByRole('button', {name: 'Choose V2'}));

        expect(screen.getByText('Selected V2')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'Change Version'}));

        expect(screen.getByText('Select deployment')).toBeInTheDocument();
        expect(screen.queryByText('Selected V2')).not.toBeInTheDocument();
    });

    it('should clear the version error once a version is selected', async () => {
        render(<BasicStepHarness />);

        await userEvent.click(screen.getByRole('button', {name: 'Choose Learn ByteChef by doing'}));
        await userEvent.click(screen.getByRole('button', {name: 'Next'}));

        expect(screen.getByText('Version')).toHaveClass('text-destructive');

        await userEvent.click(screen.getByRole('button', {name: 'Choose AI Agent'}));
        await userEvent.click(screen.getByRole('button', {name: 'Choose V2'}));

        expect(screen.getByText('Version')).not.toHaveClass('text-destructive');
    });

    it('should lock the project when the dialog is opened for a project', () => {
        render(<BasicStepHarness defaultValues={{name: 'AI Agent', projectId: 2}} projectLocked />);

        expect(screen.getByRole('button', {name: 'Choose Learn ByteChef by doing'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Choose AI Agent'})).toBeDisabled();
    });

    it('should let the user pick the project when the dialog is opened without one', () => {
        render(<BasicStepHarness />);

        expect(screen.getByRole('button', {name: 'Choose AI Agent'})).toBeEnabled();
    });

    it('should name the deployment after a preset project when no name is given', () => {
        render(<BasicStepHarness defaultValues={{projectId: 2}} projectLocked />);

        expect(screen.getByPlaceholderText('My CRM Project')).toHaveValue('AI Agent');
    });

    it('should keep the name empty once the user clears it', async () => {
        render(<BasicStepHarness defaultValues={{projectId: 2}} projectLocked />);

        await userEvent.clear(screen.getByPlaceholderText('My CRM Project'));

        expect(screen.getByPlaceholderText('My CRM Project')).toHaveValue('');
    });

    it('should replace an automatically filled name when another project is selected', async () => {
        render(<BasicStepHarness />);

        await userEvent.click(screen.getByRole('button', {name: 'Choose Learn ByteChef by doing'}));

        expect(screen.getByPlaceholderText('My CRM Project')).toHaveValue('Learn ByteChef by doing');

        await userEvent.click(screen.getByRole('button', {name: 'Choose AI Agent'}));

        expect(screen.getByPlaceholderText('My CRM Project')).toHaveValue('AI Agent');
    });

    it('should keep a name the user typed when another project is selected', async () => {
        render(<BasicStepHarness />);

        await userEvent.type(screen.getByPlaceholderText('My CRM Project'), 'My deployment');
        await userEvent.click(screen.getByRole('button', {name: 'Choose Learn ByteChef by doing'}));
        await userEvent.click(screen.getByRole('button', {name: 'Choose AI Agent'}));

        expect(screen.getByPlaceholderText('My CRM Project')).toHaveValue('My deployment');
    });

    it('should clear the version picked from an existing deployment when switching to the new tab', async () => {
        render(
            <TabsHarness
                projectDeployments={
                    [
                        {environmentId: 1, id: 7, name: 'Production', projectId: 1, projectVersion: 3},
                    ] as ProjectDeployment[]
                }
            />
        );

        expect(screen.getByText('Selected V3')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', {name: 'New'}));

        expect(screen.queryByText('Selected V3')).not.toBeInTheDocument();
    });

    it('should mark only the required fields with an asterisk', async () => {
        render(<BasicStepHarness />);

        await userEvent.click(screen.getByRole('button', {name: 'Choose Learn ByteChef by doing'}));

        expect(screen.getByText('Project', {selector: 'label'})).toHaveTextContent(/^Project\*$/);
        expect(screen.getByText('Name', {selector: 'label'})).toHaveTextContent(/^Name\*$/);
        expect(screen.getByText('Version', {selector: 'label'})).toHaveTextContent(/^Version\*$/);
        expect(screen.getByText('Description', {selector: 'label'})).toHaveTextContent(/^Description$/);
    });
});
