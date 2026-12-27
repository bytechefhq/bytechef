/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.unified.web.rest.accounting.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.unified.pagination.CursorPageRequest;
import com.bytechef.ee.embedded.unified.web.rest.accounting.model.ListAccountsPageableParameterModel;
import org.junit.jupiter.api.Test;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.data.domain.Sort;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AccountingListAccountsPageableParameterModelMapperTest {

    @Test
    void testConversionServiceConvertsThePageableParameters() {
        DefaultConversionService conversionService = new DefaultConversionService();

        conversionService.addConverter(new AccountingListAccountsPageableParameterModelMapperImpl());

        ListAccountsPageableParameterModel pageableModel = new ListAccountsPageableParameterModel()
            .continuationToken("token")
            .direction("DESC")
            .size(10)
            .sort("name");

        assertThat(conversionService.convert(pageableModel, CursorPageRequest.class))
            .isEqualTo(CursorPageRequest.of("token", 10, "name", Sort.Direction.DESC));
    }
}
