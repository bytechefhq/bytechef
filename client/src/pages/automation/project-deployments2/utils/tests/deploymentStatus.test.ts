import {
    Project,
    ProjectDeployment,
    ProjectDeploymentWorkflow,
    ProjectStatus,
    ProjectVersion,
} from '@/shared/middleware/automation/configuration';
import {describe, expect, it} from 'vitest';

import {
    buildDeploymentGroups,
    countDeploymentsByStatusFilter,
    freezeDeploymentGroups,
    getDeploymentAttention,
    getDeploymentSortDirectionLabel,
    getLatestPublishedVersion,
    groupDeploymentsByProject,
    isUpdateAvailable,
    matchesDeploymentSearch,
    matchesDeploymentStatusFilter,
    sortDeployments,
} from '../deploymentStatus';

const publishedDate = new Date('2026-01-01');

const workflow = (overrides: Partial<ProjectDeploymentWorkflow>) =>
    ({enabled: true, workflowId: 'workflow', ...overrides}) as ProjectDeploymentWorkflow;

const deployment = (overrides: Partial<ProjectDeployment>) =>
    ({
        enabled: true,
        id: 1,
        name: 'Deployment',
        projectDeploymentWorkflows: [workflow({})],
        projectId: 1,
        projectVersion: 1,
        ...overrides,
    }) as ProjectDeployment;

const project = (overrides: Partial<Project>) =>
    ({id: 1, lastProjectVersion: 2, lastPublishedDate: publishedDate, name: 'Project', ...overrides}) as Project;

describe('getDeploymentAttention', () => {
    it('ignores a failed run in a disabled workflow', () => {
        expect(
            getDeploymentAttention(
                deployment({
                    projectDeploymentWorkflows: [
                        workflow({}),
                        workflow({enabled: false, lastExecutionStatus: 'FAILED'}),
                    ],
                })
            )
        ).toBeUndefined();
    });

    it('ignores a disabled deployment, whatever its workflows did', () => {
        expect(
            getDeploymentAttention(
                deployment({enabled: false, projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})]})
            )
        ).toBeUndefined();
    });

    it('flags an enabled deployment whose workflows are all disabled', () => {
        expect(getDeploymentAttention(deployment({projectDeploymentWorkflows: [workflow({enabled: false})]}))).toEqual({
            kind: 'noEnabledWorkflows',
        });
    });

    it('does not flag an enabled deployment that has no workflows, since it has only apps', () => {
        expect(getDeploymentAttention(deployment({projectDeploymentWorkflows: []}))).toBeUndefined();
        expect(getDeploymentAttention(deployment({projectDeploymentWorkflows: undefined}))).toBeUndefined();
    });

    it('counts failed and payment-required runs and keeps the latest failure time', () => {
        const earlier = new Date('2026-02-01T10:00:00');
        const later = new Date('2026-02-02T10:00:00');

        expect(
            getDeploymentAttention(
                deployment({
                    projectDeploymentWorkflows: [
                        workflow({lastExecutionDate: earlier, lastExecutionStatus: 'FAILED', workflowId: 'first'}),
                        workflow({
                            lastExecutionDate: later,
                            lastExecutionStatus: 'PAYMENT_REQUIRED',
                            workflowId: 'latest',
                        }),
                        workflow({lastExecutionStatus: 'COMPLETED'}),
                    ],
                })
            )
        ).toEqual({failedAt: later, kind: 'failedRun', workflowCount: 2, workflowId: 'latest'});
    });
});

describe('getLatestPublishedVersion and isUpdateAvailable', () => {
    const version = (versionNumber: number, status: ProjectStatus) =>
        ({status, version: versionNumber}) as ProjectVersion;

    it('reports no published version when only the draft exists', () => {
        expect(getLatestPublishedVersion([version(1, ProjectStatus.Draft)])).toBeUndefined();
        expect(getLatestPublishedVersion(undefined)).toBeUndefined();
    });

    it('takes the highest published version when a later published version was deleted', () => {
        const versionsWithGap = [
            version(1, ProjectStatus.Published),
            version(2, ProjectStatus.Published),
            version(4, ProjectStatus.Draft),
        ];

        expect(getLatestPublishedVersion(versionsWithGap)).toBe(2);
        expect(isUpdateAvailable(deployment({projectVersion: 2}), getLatestPublishedVersion(versionsWithGap))).toBe(
            false
        );
    });

    it('reports an update when a newer version is published than the deployment runs', () => {
        expect(isUpdateAvailable(deployment({projectVersion: 3}), 4)).toBe(true);
        expect(isUpdateAvailable(deployment({projectVersion: 4}), 4)).toBe(false);
        expect(isUpdateAvailable(deployment({projectVersion: 1}), undefined)).toBe(false);
    });
});

describe('buildDeploymentGroups', () => {
    const failing = deployment({
        id: 1,
        name: 'Failing',
        projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})],
    });
    const healthy = deployment({id: 2, name: 'Healthy'});
    const frozen = freezeDeploymentGroups([failing, healthy]);

    it('pins the deployments that need attention above the rest', () => {
        expect(buildDeploymentGroups([failing, healthy], undefined)).toEqual([
            {deployments: [failing], kind: 'attention'},
            {deployments: [healthy], kind: 'rest'},
        ]);
    });

    it('lists everything in one group when nothing needs attention', () => {
        expect(buildDeploymentGroups([healthy], undefined)).toEqual([{deployments: [healthy], kind: 'all'}]);
    });

    it('keeps a recovered deployment in the attention group while the membership is frozen', () => {
        const recovered = deployment({id: 1, name: 'Failing'});

        expect(buildDeploymentGroups([recovered, healthy], frozen)).toEqual([
            {deployments: [recovered], kind: 'attention'},
            {deployments: [healthy], kind: 'rest'},
        ]);
    });

    it('places a deployment that appears after the freeze by its live state', () => {
        const newlyFailing = deployment({
            id: 3,
            name: 'New',
            projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})],
        });

        expect(buildDeploymentGroups([healthy, newlyFailing], frozen)).toEqual([
            {deployments: [newlyFailing], kind: 'attention'},
            {deployments: [healthy], kind: 'rest'},
        ]);
    });

    it('keeps a known deployment that starts failing in the rest while the membership is frozen', () => {
        const nowFailing = deployment({
            id: 2,
            name: 'Healthy',
            projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})],
        });

        expect(buildDeploymentGroups([failing, nowFailing], frozen)).toEqual([
            {deployments: [failing], kind: 'attention'},
            {deployments: [nowFailing], kind: 'rest'},
        ]);
    });
});

describe('filters, search and sort', () => {
    const projects = [project({id: 1, lastProjectVersion: 3, name: 'Billing'})];
    const latestPublishedVersions = new Map([[1, 2]]);
    const outdated = deployment({id: 1, name: 'Outdated', projectVersion: 1});
    const disabled = deployment({enabled: false, id: 2, name: 'Paused', projectVersion: 2});
    const failing = deployment({
        id: 3,
        name: 'Failing',
        projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})],
        projectVersion: 2,
    });

    it('counts each status chip', () => {
        expect(countDeploymentsByStatusFilter([outdated, disabled, failing], latestPublishedVersions)).toEqual({
            all: 3,
            attention: 1,
            disabled: 1,
            enabled: 2,
            updateAvailable: 1,
        });
    });

    it('filters and counts Needs attention by the frozen membership', () => {
        const recovered = deployment({id: 3, name: 'Failing', projectVersion: 2});
        const nowFailing = deployment({
            id: 1,
            name: 'Outdated',
            projectDeploymentWorkflows: [workflow({lastExecutionStatus: 'FAILED'})],
            projectVersion: 1,
        });
        const freeze = freezeDeploymentGroups([outdated, failing]);

        expect(matchesDeploymentStatusFilter(recovered, latestPublishedVersions, 'attention', freeze)).toBe(true);
        expect(matchesDeploymentStatusFilter(nowFailing, latestPublishedVersions, 'attention', freeze)).toBe(false);
        expect(countDeploymentsByStatusFilter([recovered, nowFailing], latestPublishedVersions, freeze).attention).toBe(
            1
        );
    });

    it('matches the deployment name or its project name', () => {
        expect(matchesDeploymentSearch(outdated, projects, 'outd')).toBe(true);
        expect(matchesDeploymentSearch(outdated, projects, 'billing')).toBe(true);
        expect(matchesDeploymentSearch(outdated, projects, 'crm')).toBe(false);
    });

    it('sorts by last run newest first, runs never seen last', () => {
        const ranEarlier = deployment({id: 4, lastExecutionDate: new Date('2026-01-01'), name: 'A'});
        const ranLater = deployment({id: 5, lastExecutionDate: new Date('2026-03-01'), name: 'B'});
        const neverRan = deployment({id: 6, name: 'C'});

        expect(
            sortDeployments([neverRan, ranEarlier, ranLater], {direction: 'desc', key: 'lastRun'}).map(
                (sortedDeployment) => sortedDeployment.name
            )
        ).toEqual(['B', 'A', 'C']);
    });
});

describe('version sort, sort labels, project groups and freezing', () => {
    it('sorts by version highest first, then by name', () => {
        const deployments = [
            deployment({id: 1, name: 'B', projectVersion: 1}),
            deployment({id: 2, name: 'A', projectVersion: 3}),
            deployment({id: 3, name: 'C', projectVersion: 1}),
            deployment({id: 4, name: 'D', projectVersion: undefined}),
        ];

        expect(
            sortDeployments(deployments, {direction: 'desc', key: 'version'}).map(
                (sortedDeployment) => sortedDeployment.name
            )
        ).toEqual(['A', 'B', 'C', 'D']);
    });

    it('describes each sort direction', () => {
        expect(getDeploymentSortDirectionLabel('name', 'asc')).toBe('A to Z');
        expect(getDeploymentSortDirectionLabel('name', 'desc')).toBe('Z to A');
        expect(getDeploymentSortDirectionLabel('version', 'desc')).toBe('Highest first');
        expect(getDeploymentSortDirectionLabel('version', 'asc')).toBe('Lowest first');
        expect(getDeploymentSortDirectionLabel('lastRun', 'desc')).toBe('Newest first');
        expect(getDeploymentSortDirectionLabel('lastRun', 'asc')).toBe('Oldest first');
    });

    it('groups deployments by project by name, with unknown projects last', () => {
        const projects = [
            {id: 10, name: 'Zeta'},
            {id: 20, name: 'Alpha'},
        ];

        const groups = groupDeploymentsByProject(
            [
                deployment({id: 1, name: 'Orphan', projectId: 99}),
                deployment({id: 2, name: 'First', projectId: 10}),
                deployment({id: 3, name: 'Second', projectId: 20}),
                deployment({id: 4, name: 'Third', projectId: 10}),
            ],
            projects
        );

        expect(groups.map((group) => [group.projectName, group.deployments.length])).toEqual([
            ['Alpha', 1],
            ['Zeta', 2],
            ['Unknown project', 1],
        ]);
    });

    it('skips deployments without an id when freezing the groups', () => {
        const freeze = freezeDeploymentGroups([
            deployment({id: undefined, projectDeploymentWorkflows: [workflow({enabled: false})]}),
            deployment({id: 7, projectDeploymentWorkflows: [workflow({enabled: false})]}),
        ]);

        expect([...freeze.knownIds]).toEqual([7]);
        expect([...freeze.attentionIds]).toEqual([7]);
    });
});
