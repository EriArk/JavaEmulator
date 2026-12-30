/*
 * Copyright 2018 Nikita Shakarun
 * Copyright 2019-2022 Yury Kharchenko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.appsdb;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.room.Update;
import androidx.sqlite.db.SupportSQLiteQuery;

import java.util.List;

import io.reactivex.Flowable;
import io.reactivex.Single;
import ru.playsoftware.j2meloader.applist.AppItem;

@Dao
public interface AppItemDao {

	@RawQuery(observedEntities = AppItem.class)
	Flowable<List<AppItem>> getAll(SupportSQLiteQuery query);

	@RawQuery(observedEntities = AppItem.class)
	Single<List<AppItem>> getAllSingle(SupportSQLiteQuery query);

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	void insert(AppItem item);

	@Insert(onConflict = OnConflictStrategy.ABORT)
	long insertImported(AppItem item);

	@Query("SELECT * FROM apps WHERE path = :path LIMIT 1")
	AppItem getByPath(String path);

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	void insert(List<AppItem> items);

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	long insertIndexed(AppItem item);

	@Query("SELECT EXISTS(SELECT 1 FROM apps WHERE preparationState IS NOT 'detached' AND (sourceKey = :key OR sourceUri = :uri "
			+ "OR id IN (SELECT appId FROM source_aliases WHERE sourceKey = :key)))")
	boolean containsIndexedSource(String key, String uri);

	@Update
	void update(AppItem item);

	@Query("UPDATE apps SET imagePath = :icon, coverPath = :cover WHERE id = :id AND path = :path")
	int updateArtwork(int id, String path, String icon, String cover);

	@Delete
	void delete(AppItem item);

	@Delete
	void delete(List<AppItem> items);

	@Query("DELETE FROM apps")
	void deleteAll();

	@Query("SELECT * FROM apps WHERE title = :name AND author = :vendor AND preparationState IS NOT 'detached' "
			+ "ORDER BY preparationState = 'ready' DESC, id LIMIT 1")
	AppItem get(String name, String vendor);

	@Query("SELECT * FROM apps WHERE id = :id")
	AppItem get(int id);

	@Query("SELECT * FROM apps WHERE sourceKey = :sourceKey LIMIT 1")
	AppItem getBySourceKey(String sourceKey);

	@Query("SELECT * FROM apps WHERE sourceHash = :hash AND preparationState IS NOT 'detached' ORDER BY id")
	List<AppItem> getBySourceHash(String hash);

	@Query("SELECT apps.* FROM apps JOIN source_aliases ON apps.id = source_aliases.appId "
			+ "WHERE source_aliases.sourceKey = :key AND source_aliases.fingerprint = :fingerprint")
	AppItem getSourceAlias(String key, String fingerprint);

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	void rememberSourceAlias(SourceAlias alias);

	@Query("SELECT indexedTitle FROM folder_links WHERE document = :document AND uri = :uri LIMIT 1")
	String indexedTitle(String document, String uri);

	@Query("SELECT * FROM folder_links")
	List<FolderLink> folderLinks();

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	void linkFolder(List<FolderLink> links);

	@Query("DELETE FROM folder_links WHERE folder = :folder")
	void unlinkFolder(String folder);

	@Query("SELECT * FROM apps WHERE sourceUri IS NOT NULL OR sourceKey IS NOT NULL ORDER BY id")
	List<AppItem> sourcedGames();

	@Query("SELECT * FROM source_aliases")
	List<SourceAlias> sourceAliases();
}
