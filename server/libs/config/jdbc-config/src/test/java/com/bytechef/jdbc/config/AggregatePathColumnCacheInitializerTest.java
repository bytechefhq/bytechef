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

package com.bytechef.jdbc.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.core.convert.DataAccessStrategyFactory;
import org.springframework.data.jdbc.core.convert.JdbcConverter;
import org.springframework.data.jdbc.core.convert.MappingJdbcConverter;
import org.springframework.data.jdbc.core.convert.QueryMappingConfiguration;
import org.springframework.data.jdbc.core.dialect.JdbcPostgresDialect;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import org.springframework.data.jdbc.repository.support.JdbcRepositoryFactory;
import org.springframework.data.relational.core.mapping.RelationalMappingContext;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;

/**
 * @author Ivica Cardic
 */
class AggregatePathColumnCacheInitializerTest {

    private static final int ROUND_COUNT = 300;
    private static final int THREAD_COUNT = 8;

    @Test
    void testFirstDerivedDeletesRunConcurrently() throws Exception {
        List<CustomerRepository> customerRepositories = new ArrayList<>();

        for (int round = 0; round < ROUND_COUNT; round++) {
            customerRepositories.add(createCustomerRepository());
        }

        CyclicBarrier cyclicBarrier = new CyclicBarrier(THREAD_COUNT);

        try (ExecutorService executorService = Executors.newFixedThreadPool(THREAD_COUNT)) {
            for (CustomerRepository customerRepository : customerRepositories) {
                List<Future<?>> futures = new ArrayList<>();

                for (int thread = 0; thread < THREAD_COUNT; thread++) {
                    futures.add(executorService.submit(() -> {
                        cyclicBarrier.await();

                        customerRepository.deleteAllByName("name");

                        return null;
                    }));
                }

                for (Future<?> future : futures) {
                    assertThatCode(future::get).doesNotThrowAnyException();
                }
            }
        }
    }

    private static CustomerRepository createCustomerRepository() {
        JdbcMappingContext mappingContext = new JdbcMappingContext();
        JdbcConverter jdbcConverter = new MappingJdbcConverter(mappingContext, (identifier, path) -> List.of());

        NamedParameterJdbcOperations jdbcOperations = mock(NamedParameterJdbcOperations.class);

        DataAccessStrategyFactory dataAccessStrategyFactory = new DataAccessStrategyFactory(
            jdbcConverter, jdbcOperations, JdbcPostgresDialect.INSTANCE, QueryMappingConfiguration.EMPTY);

        JdbcRepositoryFactory jdbcRepositoryFactory = new JdbcRepositoryFactory(
            dataAccessStrategyFactory.create(), mappingContext, jdbcConverter, JdbcPostgresDialect.INSTANCE,
            event -> {},
            jdbcOperations);

        CustomerRepository customerRepository = jdbcRepositoryFactory.getRepository(CustomerRepository.class);

        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

        beanFactory.registerSingleton("jdbcMappingContext", mappingContext);

        AggregatePathColumnCacheInitializer aggregatePathColumnCacheInitializer =
            new AggregatePathColumnCacheInitializer(beanFactory.getBeanProvider(RelationalMappingContext.class));

        aggregatePathColumnCacheInitializer.afterSingletonsInstantiated();

        return customerRepository;
    }

    interface CustomerRepository extends ListCrudRepository<Customer, Long> {

        void deleteAllByName(String name);
    }

    record Address(String city) {
    }

    record Customer(@Id Long id, String name, Set<CustomerOrder> orders, Set<Address> addresses) {
    }

    record CustomerOrder(@Id Long id, Set<OrderItem> items) {
    }

    record OrderItem(String title) {
    }
}
