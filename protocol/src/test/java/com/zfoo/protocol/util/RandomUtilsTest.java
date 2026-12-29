/*
 * Copyright (C) 2020 The zfoo Authors
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed
 * on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */

package com.zfoo.protocol.util;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;
import java.util.Set;

/**
 * @author godotg
 */
public class RandomUtilsTest {

    @Test
    public void randomEleSetWithDuplicatesTest() {
        var list = List.of(1, 1, 1, 1, 2);
        // the elements are picked at random, so repeat to cover every index
        for (int i = 0; i < 1000; i++) {
            Assert.assertEquals(Set.of(1, 2), RandomUtils.randomEleSet(list, 2));

            var one = RandomUtils.randomEleSet(list, 1);
            Assert.assertEquals(1, one.size());
            Assert.assertTrue(list.containsAll(one));
        }
    }

    @Test
    public void randomEleSetWithoutDuplicatesTest() {
        var list = List.of(1, 2, 3);
        for (int i = 0; i < 1000; i++) {
            Assert.assertEquals(Set.of(1, 2, 3), RandomUtils.randomEleSet(list, 3));
        }
    }

    @Test
    public void randomEleSetZeroCountTest() {
        Assert.assertTrue(RandomUtils.randomEleSet(List.of(1, 1, 2), 0).isEmpty());
        Assert.assertTrue(RandomUtils.randomEleSet(List.of(), 0).isEmpty());
    }

    @Test
    public void randomEleSetCountTooLargeTest() {
        Assert.assertThrows(IllegalArgumentException.class, () -> RandomUtils.randomEleSet(List.of(1, 1, 2), 3));
    }

}
