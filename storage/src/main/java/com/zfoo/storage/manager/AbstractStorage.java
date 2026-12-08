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

package com.zfoo.storage.manager;

import com.zfoo.protocol.collection.CollectionUtils;
import com.zfoo.protocol.exception.RunException;
import com.zfoo.protocol.util.*;
import com.zfoo.storage.anno.Index;
import com.zfoo.storage.interpreter.ResourceInterpreter;
import com.zfoo.storage.model.IStorage;
import com.zfoo.storage.model.IdDef;
import com.zfoo.storage.model.IndexDef;
import com.zfoo.storage.util.function.Func1;
import com.zfoo.storage.util.lambda.IdeaProxyLambdaMeta;
import com.zfoo.storage.util.lambda.ReflectLambdaMeta;
import com.zfoo.storage.util.lambda.SerializedLambda;
import com.zfoo.storage.util.lambda.ShadowLambdaMeta;
import org.springframework.lang.Nullable;
import org.springframework.util.ConcurrentReferenceHashMap;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.*;

/**
 * @author godotg
 */
public abstract class AbstractStorage<K, V> implements IStorage<K, V> {
    // Cache of index lookup functions to index field names. Method references do not override equals, so only a
    // reused Func1 instance hits the cache; callers should keep hot-path method references in static final fields.
    // Entries are soft references and can be cleared under memory pressure, so new Func1 instances do not leak.
    private ConcurrentReferenceHashMap<Func1<V, ?>, String> funcCaches = new ConcurrentReferenceHashMap<>();
    // non-unique index
    protected Map<String, Map<Object, List<V>>> indexMap = new HashMap<>();
    // unique index
    protected Map<String, Map<Object, V>> uniqueIndexMap = new HashMap<>();

    protected Class<?> clazz;
    protected IdDef idDef;
    protected Map<String, IndexDef> indexDefMap;
    // Unused resource tables have their data cleared to save memory.
    protected boolean recycle = true;

    public static AbstractStorage<?, ?> parse(InputStream inputStream, Class<?> resourceClazz, String suffix) {
        var idDef = IdDef.valueOf(resourceClazz);
        var indexDefMap = Collections.unmodifiableMap(IndexDef.createResourceIndexes(resourceClazz));

        try {
            var list = ResourceInterpreter.read(inputStream, resourceClazz, suffix);
            // Check for duplicate ids
            var set = new HashSet<>();
            for (var value : list) {
                var id = ReflectionUtils.getField(idDef.getField(), value);
                if (id == null) {
                    throw new RuntimeException("There is an item with an unconfigured id in the static resource");
                }
                if (set.contains(id)) {
                    throw new RuntimeException(StringUtils.format("Duplicate [id:{}] of static resource [resource:{}]", id, resourceClazz.getSimpleName()));
                }
                set.add(id);
            }

            var idType = idDef.getField().getType();
            if (idType == int.class || idType == Integer.class) {
                return new StorageInt<>(resourceClazz, idDef, indexDefMap, list);
            } else if (idType == long.class || idType == Long.class) {
                return new StorageLong<>(resourceClazz, idDef, indexDefMap, list);
            } else {
                return new StorageObject<>(resourceClazz, idDef, indexDefMap, list);
            }
        } catch (Throwable e) {
            throw new RuntimeException(e.getMessage(), e);
        } finally {
            IOUtils.closeIO(inputStream);
        }
    }

    public AbstractStorage(Class<?> clazz, IdDef idDef, Map<String, IndexDef> indexDefMap, List<?> values) {
        this.clazz = clazz;
        this.idDef = idDef;
        this.indexDefMap = indexDefMap;
        for (var value : values) {
            // Add resource
            @SuppressWarnings("unchecked")
            var v = (V) value;
            // Add index
            for (var def : indexDefMap.values()) {
                // Use field name as the index name
                var indexKey = def.getField().getName();
                var indexValue = ReflectionUtils.getField(def.getField(), v);
                if (def.isUnique()) {
                    var uniqueIndex = uniqueIndexMap.computeIfAbsent(indexKey, it -> new HashMap<>(values.size()));
                    if (uniqueIndex.put(indexValue, v) != null) {
                        throw new RuntimeException(StringUtils.format("Duplicate unique index [index:{}][value:{}] of static resource [class:{}]", indexKey, indexValue, clazz.getName()));
                    }
                } else {
                    var index = indexMap.computeIfAbsent(indexKey, it -> new HashMap<>(values.size()));
                    var list = index.computeIfAbsent(indexValue, it -> new ArrayList<V>());
                    list.add(v);
                }
            }
        }
    }

    @Override
    public <INDEX> List<V> getIndexes(Func1<V, INDEX> func, INDEX index) {
        String indexName = getMethodToField(func);
        var indexValues = indexMap.get(indexName);
        AssertionUtils.notNull(indexValues, "The index of [indexName:{}] does not exist in the static resource [resource:{}]", indexName, clazz.getSimpleName());
        var values = indexValues.get(index);
        if (CollectionUtils.isEmpty(values)) {
            return Collections.emptyList();
        }
        return values;
    }

    @Nullable
    @Override
    public <INDEX> V getUniqueIndex(Func1<V, INDEX> func, INDEX index) {
        String uniqueIndexName = getMethodToField(func);
        var indexValueMap = uniqueIndexMap.get(uniqueIndexName);
        AssertionUtils.notNull(indexValueMap, "There is no a unique index for [uniqueIndexName:{}] in the static resource [resource:{}]", uniqueIndexName, clazz.getSimpleName());
        var value = indexValueMap.get(index);
        return value;
    }

    @Override
    public void recycleStorage() {
        funcCaches = null;
        indexMap = null;
        uniqueIndexMap = null;
        clazz = null;
        idDef = null;
        indexDefMap = null;
        recycle = true;
    }

    @Override
    public boolean isRecycle() {
        return recycle;
    }

    @Override
    public void setRecycle(boolean recycle) {
        this.recycle = recycle;
    }

    @Override
    public IdDef getIdDef() {
        return idDef;
    }

    /**
     * Resolve the index field name from a method reference such as {@code StudentResource::getName}.
     * Resolving costs reflection on every miss (or applying {@code func} to the resources as a fallback),
     * so the result is cached in {@link #funcCaches} per {@code func} instance.
     */
    private <INDEX> String getMethodToField(Func1<V, INDEX> func) {
        var indexName = funcCaches.get(func);
        if (indexName != null) {
            return indexName;
        }

        // 1. In IDEA debug mode, the lambda expression is a proxy
        if (func instanceof Proxy) {
            try {
                var lambda = new IdeaProxyLambdaMeta((Proxy) func);
                indexName = FieldUtils.getMethodToField(clazz, lambda.getImplMethodName());
            } catch (Throwable t) {
            }
        }

        // 2. Read via reflection
        if (indexName == null) {
            try {
                var method = func.getClass().getDeclaredMethod("writeReplace");
                ReflectionUtils.makeAccessible(method);
                var lambda = new ReflectLambdaMeta((java.lang.invoke.SerializedLambda) method.invoke(func));
                indexName = FieldUtils.getMethodToField(clazz, lambda.getImplMethodName());
            } catch (Throwable t) {
            }
        }

        // 3. Fallback to serialization if reflection fails
        if (indexName == null) {
            try {
                var lambda = new ShadowLambdaMeta(SerializedLambda.extract(func));
                indexName = FieldUtils.getMethodToField(clazz, lambda.getImplMethodName());
            } catch (Throwable t) {
            }
        }

        // 4. Resolve by applying func to resource entries (suitable for GraalVM environments)
        if (indexName == null) {
            try {
                var fields = Arrays.stream(clazz.getDeclaredFields())
                        .filter(it -> it.isAnnotationPresent(Index.class))
                        .peek(ReflectionUtils::makeAccessible)
                        .toList();

                for (var value : getAll()) {
                    var r = func.apply(value);
                    if (r == null) {
                        continue;
                    }
                    var count = 0;
                    for (var field : fields) {
                        var fieldValue = ReflectionUtils.getField(field, value);
                        if (Objects.equals(r, fieldValue) && r.getClass() == fieldValue.getClass()) {
                            indexName = field.getName();
                            count++;
                        }
                    }
                    if (count == 1) {
                        break;
                    }
                }
            } catch (Exception e) {
            }
        }

        // Throw exception if no method can determine the Func field name
        if (indexName == null) {
            throw new RunException("can not get indexName from func:[{}]", func);
        }

        funcCaches.put(func, indexName);
        return indexName;
    }
}
