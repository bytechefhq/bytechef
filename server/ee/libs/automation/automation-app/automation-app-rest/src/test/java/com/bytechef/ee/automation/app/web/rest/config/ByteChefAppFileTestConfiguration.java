/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest.config;

import com.bytechef.ee.automation.app.web.rest.ByteChefAppFileApiController;
import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiterImpl;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 */
@Configuration
@Import({
    ByteChefAppCallTestConfiguration.class, ByteChefAppFileApiController.class, DataTableFileReadLimiterImpl.class
})
public class ByteChefAppFileTestConfiguration {

    @Bean
    DataTableFileContentWriter dataTableFileContentWriter(TestClock testClock) {
        return new DataTableFileContentWriter(testClock);
    }

    @Bean
    ResponseStreamFilter responseStreamFilter() {
        return new ResponseStreamFilter();
    }

    @Bean
    TestClock testClock() {
        return new TestClock();
    }
}
