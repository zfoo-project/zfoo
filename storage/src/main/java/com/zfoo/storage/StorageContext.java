/*
 * Copyright (C) 2020 The zfoo Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed
 * on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and limitations under the License.
 */

package com.zfoo.storage;

import com.zfoo.scheduler.util.StopWatch;
import com.zfoo.storage.manager.IStorageManager;
import com.zfoo.storage.util.function.Func1;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ApplicationContextEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.core.Ordered;

import java.util.List;

/**
 * @author godotg
 */
public class StorageContext implements ApplicationListener<ApplicationContextEvent>, Ordered {

    private static final Logger logger = LoggerFactory.getLogger(StorageContext.class);

    private static StorageContext instance;

    private ApplicationContext applicationContext;

    private IStorageManager storageManager;

    public static StorageContext getStorageContext() {
        return instance;
    }

    public static ApplicationContext getApplicationContext() {
        return instance.applicationContext;
    }

    public static IStorageManager getStorageManager() {
        return instance.storageManager;
    }

    public static <V, K> V get(Class<V> clazz, K id) {
        return instance.storageManager.getStorage(clazz).get(id);
    }

    /**
     * Get all resources of {@code clazz} whose non-unique index field equals {@code index}.
     * See {@link com.zfoo.storage.model.IStorage#getIndexes} for what {@code func} must be and how to reuse it.
     */
    public static <INDEX, V> List<V> getIndexes(Class<V> clazz, Func1<V, INDEX> func, INDEX index) {
        return instance.storageManager.getStorage(clazz).getIndexes(func, index);
    }

    /**
     * Get the resource of {@code clazz} whose unique index field equals {@code uindex}.
     * See {@link com.zfoo.storage.model.IStorage#getUniqueIndex} for what {@code func} must be and how to reuse it.
     */
    public static <INDEX, V> V getUniqueIndex(Class<V> clazz, Func1<V, INDEX> func, INDEX uindex) {
        return instance.storageManager.getStorage(clazz).getUniqueIndex(func, uindex);
    }

    @Override
    public void onApplicationEvent(ApplicationContextEvent event) {

        if (event instanceof ContextRefreshedEvent) {
            var stopWatch = new StopWatch();
            // Initialize context
            StorageContext.instance = this;
            instance.applicationContext = event.getApplicationContext();
            instance.storageManager = applicationContext.getBean(IStorageManager.class);

            // Initialize and load resource tables
            instance.storageManager.initBefore();

            // Inject resource table data
            instance.storageManager.inject();

            // Remove unreferenced resources to save server memory
            instance.storageManager.initAfter();
            logger.info("Storage started successfully and cost [{}] seconds", stopWatch.costSeconds());
        } else if (event instanceof ContextClosedEvent) {

        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
