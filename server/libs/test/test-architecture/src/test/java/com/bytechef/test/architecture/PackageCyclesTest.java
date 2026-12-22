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

package com.bytechef.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class PackageCyclesTest {

    @Test
    void testFindLinksLeavesOutPackagesWithoutACycle() {
        assertThat(PackageCycles.findLinks(Map.of("a", Set.of("b"), "b", Set.of("c")))).isEmpty();
    }

    @Test
    void testFindLinksReturnsBothLinksOfATwoPackageCycle() {
        assertThat(PackageCycles.findLinks(Map.of("a", Set.of("b"), "b", Set.of("a"))))
            .containsExactly(new PackageCycles.Link("a", "b"), new PackageCycles.Link("b", "a"));
    }

    @Test
    void testFindLinksLeavesOutLinksIntoAndOutOfACycle() {
        Map<String, Set<String>> dependencies = Map.of(
            "in", Set.of("a"), "a", Set.of("b"), "b", Set.of("c"), "c", Set.of("a", "out"));

        assertThat(PackageCycles.findLinks(dependencies))
            .containsExactly(
                new PackageCycles.Link("a", "b"), new PackageCycles.Link("b", "c"), new PackageCycles.Link("c", "a"));
    }

    @Test
    void testFindLinksKeepsSeparateCyclesApart() {
        Map<String, Set<String>> dependencies = Map.of(
            "a", Set.of("b"), "b", Set.of("a", "c"), "c", Set.of("d"), "d", Set.of("c"));

        List<PackageCycles.Link> links = PackageCycles.findLinks(dependencies);

        assertThat(links).hasSize(4)
            .doesNotContain(new PackageCycles.Link("b", "c"));
    }

    @Test
    void testFindLinksReturnsANewLinkInsideAnExistingCycle() {
        Map<String, Set<String>> dependencies = Map.of("a", Set.of("b", "c"), "b", Set.of("c"), "c", Set.of("a"));

        assertThat(PackageCycles.findLinks(dependencies)).contains(new PackageCycles.Link("a", "c"));
    }

    @Test
    void testFindLinksIgnoresAPackageThatDependsOnItself() {
        assertThat(PackageCycles.findLinks(Map.of("a", Set.of("a")))).isEmpty();
    }
}
