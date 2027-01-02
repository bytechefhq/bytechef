/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.huawei.cloud.connection;

import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.ee.component.huawei.cloud.constant.HuaweiCloudConstants.ACCESS_KEY_ID;
import static com.bytechef.ee.component.huawei.cloud.constant.HuaweiCloudConstants.ENDPOINT_SUFFIX;
import static com.bytechef.ee.component.huawei.cloud.constant.HuaweiCloudConstants.PROJECT_ID;
import static com.bytechef.ee.component.huawei.cloud.constant.HuaweiCloudConstants.REGION;
import static com.bytechef.ee.component.huawei.cloud.constant.HuaweiCloudConstants.SECRET_ACCESS_KEY;

import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.Property.ControlType;

/**
 * @author Ivica Cardic
 * @version ee
 */
public final class HuaweiCloudConnection {

    public static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .authorizations(
            authorization(Authorization.AuthorizationType.CUSTOM)
                .title("Access Keys")
                .properties(
                    string(ACCESS_KEY_ID)
                        .label("Access Key ID")
                        .description("The access key (AK) of an IAM user.")
                        .required(true),
                    string(SECRET_ACCESS_KEY)
                        .label("Secret Access Key")
                        .description("The secret key (SK) of the access key.")
                        .controlType(ControlType.PASSWORD)
                        .required(true),
                    string(REGION)
                        .label("Region")
                        .description("The region tasks run in, for example eu-west-101.")
                        .required(true),
                    string(PROJECT_ID)
                        .label("Project ID")
                        .description(
                            "The project tasks run in, for a region with more than one. Defaults to the region's own " +
                                "project.")
                        .required(false),
                    string(ENDPOINT_SUFFIX)
                        .label("Endpoint Suffix")
                        .description(
                            "What the addresses of the services end with. Defaults to myhuaweicloud.com; the " +
                                "European sovereign cloud uses myhuaweicloud.eu.")
                        .defaultValue("myhuaweicloud.com")
                        .required(false)));

    private HuaweiCloudConnection() {
    }
}
