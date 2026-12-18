import {expect} from '@playwright/test';

import {loginTest, mergeTests} from '../../fixtures';
import {
    auditEventRows,
    openAuditEventsPage,
    queryAuditEvents,
    searchAuditEvents,
    selectAuditEventType,
} from '../../utils/auditUtils';
import {createProject} from '../../utils/projectUtils';

const test = mergeTests(loginTest());

test.describe('Audit Events permission checks', () => {
    test('creating a project in the UI shows a PROJECT_CREATED event by the admin instead of a passed permission check', async ({
        authenticatedPage,
    }) => {
        const {id: projectId, name: projectName} = await createProject(authenticatedPage);

        await openAuditEventsPage(authenticatedPage);

        await selectAuditEventType(authenticatedPage, 'PROJECT_CREATED');
        await searchAuditEvents(authenticatedPage, projectName);

        const projectRow = auditEventRows(authenticatedPage).first();

        await expect(projectRow).toContainText('PROJECT_CREATED');
        await expect(projectRow).toContainText('admin');

        await projectRow.click();

        const dialog = authenticatedPage.getByRole('dialog');

        await expect(dialog.getByText('projectId', {exact: true})).toBeVisible();
        await expect(dialog.getByText(projectId, {exact: true})).toBeVisible();
        await expect(dialog.getByText(projectName, {exact: true})).toBeVisible();

        const permissionChecks = await queryAuditEvents(authenticatedPage, {
            eventType: 'PERMISSION_CHECK',
            search: 'ProjectFacadeImpl.createProject',
        });

        expect(permissionChecks.content).toHaveLength(0);
    });
});
