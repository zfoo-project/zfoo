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

package com.zfoo.storage.model;

import com.zfoo.storage.util.function.Func1;
import org.springframework.lang.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * @author godotg
 */
public interface IStorage<K, V> {

    boolean contain(K id);

    boolean contain(int id);

    boolean contain(long id);

    V get(K id);

    V get(int id);

    V get(long id);

    Collection<V> getAll();

    Map<K, V> getData();

    /**
     * Get all resources whose non-unique index field equals {@code index}.
     * <p>
     * {@code func} must be a method reference to the getter (or record accessor) of a field annotated with
     * {@link com.zfoo.storage.anno.Index @Index}, such as {@code StudentResource::getName}.
     * The index name resolved from {@code func} is cached per {@code func} instance. Method references do not
     * override equals, so only the same instance matches.
     * The Java language does not promise that a method reference evaluates to the same instance each time,
     * so on hot paths keep the reference in a {@code static final} field and reuse it to make sure the cache hits.
     *
     * @param <INDEX> type of the index value
     * @param func  method reference to the getter of the index field
     * @param index index value to look up
     * @return the matching resources, or an empty list if none match
     */
    <INDEX> List<V> getIndexes(Func1<V, INDEX> func, INDEX index);

    /**
     * Get the resource whose unique index field equals {@code uindex}.
     * <p>
     * {@code func} must be a method reference to the getter (or record accessor) of a field annotated with
     * {@code @Index(unique = true)}. The same caching note as {@link #getIndexes} applies:
     * on hot paths keep the method reference in a {@code static final} field and reuse it.
     *
     * @param <INDEX> type of the index value
     * @param func   method reference to the getter of the unique index field
     * @param uindex unique index value to look up
     * @return the matching resource, or null if none matches
     */
    @Nullable
    <INDEX> V getUniqueIndex(Func1<V, INDEX> func, INDEX uindex);

    int size();

    void recycleStorage();

    boolean isRecycle();

    void setRecycle(boolean recycle);

    IdDef getIdDef();

}
