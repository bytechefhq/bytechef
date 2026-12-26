/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.data.table.web.rest.config;

import com.bytechef.platform.data.table.file.limit.DataTableFileReadLimiterImpl;
import com.bytechef.platform.data.table.file.util.DataTableFileContentWriter;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * @author Ivica Cardic
 */
@ComponentScan(basePackages = "com.bytechef.automation.data.table.web.rest")
@Configuration
@EnableAutoConfiguration
@Import({
    DataTableFileReadLimiterImpl.class, GlobalResponseEntityExceptionHandler.class
})
public class AutomationDataTableRestTestConfiguration {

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
