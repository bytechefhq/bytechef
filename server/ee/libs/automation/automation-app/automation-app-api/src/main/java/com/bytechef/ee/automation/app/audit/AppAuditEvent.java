/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.audit;

/**
 * Audit event types emitted through {@link AppAuditPublisher}.
 *
 * <p>
 * {@code APP_*} events describe state transitions on the app aggregate. Every event carries an implicit {@code appId}
 * that {@link AppAuditPublisher} attaches automatically.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AppAuditEvent {

    /**
     * A new app was persisted. Payload: {@code name}, {@code projectId}, {@code kind}, {@code portalDiscoverable}; plus
     * {@code categoryId} when a category is attached.
     */
    APP_CREATED,

    /**
     * An app was deleted. Payload: no additional keys required; {@code appId} identifies the now-removed row.
     */
    APP_DELETED,

    APP_REMOVED,

    APP_RETURNED,

    /**
     * An app was activated. Payload: {@code appId} identifies the app.
     */
    APP_ACTIVATED,

    /**
     * An app was suspended; none of its instances accepts its key until it is activated again. Payload: {@code appId}
     * identifies the app.
     */
    APP_SUSPENDED,

    /**
     * An app was made discoverable in the portal, on creation or later. Payload: {@code appId} identifies the app.
     */
    APP_PUBLISHED_TO_PORTAL,

    /**
     * An app stopped being discoverable in the portal. Payload: {@code appId} identifies the app.
     */
    APP_UNPUBLISHED_FROM_PORTAL,

    /**
     * An app was archived. Payload: {@code appId} identifies the app.
     */
    APP_ARCHIVED,

    /**
     * An app got its row in a project deployment, or its preview. Payload: {@code appInstanceId},
     * {@code projectDeploymentId} when it has one.
     */
    APP_INSTANCE_CREATED,

    /**
     * An instance's editable fields were changed. Payload: {@code appInstanceId}, {@code changedFields} among
     * {@code name}, {@code hostingTarget}, {@code url} and {@code visibility}; plus the new {@code name},
     * {@code hostingTarget} and {@code visibility} when that field changed. Published only when a field changed.
     */
    APP_INSTANCE_UPDATED,

    /**
     * An app was switched on in its project deployment. Payload: {@code appInstanceId}.
     */
    APP_INSTANCE_ENABLED,

    /**
     * An app was switched off in its project deployment. Payload: {@code appInstanceId}.
     */
    APP_INSTANCE_DISABLED,

    /**
     * An instance was deleted. Payload: {@code appInstanceId}.
     */
    APP_INSTANCE_DELETED,

    /**
     * An instance's secret key was rotated. Payload: {@code appInstanceId}.
     */
    APP_SECRET_KEY_ROTATED,

    /**
     * An instance's sign-in mode was changed. Payload: {@code appInstanceId}, {@code userAuthMode},
     * {@code previousUserAuthMode}.
     */
    APP_USER_AUTH_CHANGED,

    /**
     * A deployment of an instance reached {@code READY}, including one recorded after someone else released the code.
     * Payload: {@code appInstanceId}, {@code appDeploymentId}, {@code appVersionId}, {@code projectVersion},
     * {@code provider}; {@code sha256} when the version holds a source.
     */
    APP_DEPLOYMENT_COMPLETED,

    /**
     * A deployment of an instance was queued and handed to its provider. Payload: {@code appInstanceId},
     * {@code appDeploymentId}, {@code appVersionId}, {@code projectVersion}, {@code provider}.
     */
    APP_DEPLOYMENT_INITIATED,

    /**
     * A provider deployment of an instance failed, including one that did not finish in time. Payload:
     * {@code appInstanceId}, {@code appDeploymentId}, {@code appVersionId}, {@code provider}.
     */
    APP_DEPLOYMENT_FAILED,

    /**
     * A provider deployment of an instance was canceled. Payload: {@code appInstanceId}, {@code appDeploymentId},
     * {@code appVersionId}, {@code provider}.
     */
    APP_DEPLOYMENT_CANCELED,

    /**
     * An app's editable fields were changed. Payload: {@code changedFields}, the names of the fields whose value
     * changed among {@code name}, {@code description}, {@code icon}, {@code categoryId} and {@code portalDiscoverable};
     * plus the new {@code name}, {@code portalDiscoverable} and {@code categoryId} (absent when the category was
     * cleared) for the fields that changed. Published only when at least one field changed.
     */
    APP_UPDATED,

    /**
     * An instance's visibility was set. Payload: {@code appInstanceId}, {@code visibility}, {@code previousVisibility}.
     */
    APP_INSTANCE_VISIBILITY_CHANGED,

    /**
     * A member of the instance's workspace was granted access to an instance. Payload: {@code appInstanceId},
     * {@code userId}.
     */
    APP_INSTANCE_ACCESS_GRANTED,

    /**
     * A grant on an instance was revoked. Payload: {@code appInstanceId}, {@code userId}.
     */
    APP_INSTANCE_ACCESS_REVOKED,

    /**
     * The owner of a PRIVATE instance left the instance's workspace, so only a tenant admin can manage it now. Payload:
     * {@code appInstanceId}, {@code userId}, {@code workspaceId}.
     */
    APP_INSTANCE_OWNER_LEFT,

    APP_PLAN_SAVED,

    APP_SOURCE_ACKNOWLEDGED,

    APP_SOURCE_DRAFT_SET,

    APP_SOURCE_SAVED,

    APP_SOURCE_UNDONE,

    APP_DRAFT_ACCEPTED,

    APP_DRAFT_COMMIT_SET,

    APP_DRAFT_NEEDS_UPDATED,

    APP_DRAFT_RESTORED,

    APP_NEEDS_CONFIRMED,

    APP_NEEDS_PROPOSED,

    APP_NEEDS_PROPOSAL_DISCARDED,

    APP_NEED_WITHDRAWN,

    APP_PREVIEW_CHOICES_SET
}
