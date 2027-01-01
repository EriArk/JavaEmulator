/*
 * Copyright 2018 Nikita Shakarun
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

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.io.File;

import ru.playsoftware.j2meloader.applist.AppItem;

@Database(entities = {AppItem.class, SourceAlias.class, FolderLink.class}, version = 5, exportSchema = true)
public abstract class AppDatabase extends RoomDatabase implements AutoCloseable {

	public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
		@Override
		public void migrate(SupportSQLiteDatabase db) {
			db.execSQL("ALTER TABLE apps ADD COLUMN coverPath TEXT");
		}
	};

	public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
		@Override
		public void migrate(SupportSQLiteDatabase db) {
			// Rebuild with the exact v3 schema, without permanent SQL defaults on new columns.
			db.execSQL("CREATE TABLE apps_migrated (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
					+ "imagePath TEXT, coverPath TEXT, title TEXT, author TEXT, version TEXT, path TEXT, "
					+ "sourceUri TEXT, sourceKey TEXT, sourceHash TEXT, favorite INTEGER NOT NULL, "
					+ "lastPlayedAt INTEGER NOT NULL, playCount INTEGER NOT NULL, preparationState TEXT, lastError TEXT)");
			db.execSQL("INSERT INTO apps_migrated (id,imagePath,coverPath,title,author,version,path,"
					+ "favorite,lastPlayedAt,playCount,preparationState) "
					+ "SELECT id,imagePath,coverPath,title,author,version,path,0,0,0,'ready' FROM apps");
			db.execSQL("DROP TABLE apps");
			db.execSQL("ALTER TABLE apps_migrated RENAME TO apps");
			db.execSQL("CREATE UNIQUE INDEX index_apps_path ON apps(path)");
			db.execSQL("CREATE UNIQUE INDEX index_apps_sourceKey ON apps(sourceKey)");
		}
	};

	public abstract AppItemDao appItemDao();

	public static final Migration MIGRATION_3_4 = new Migration(3, 4) {
		@Override public void migrate(SupportSQLiteDatabase db) {
			db.execSQL("CREATE TABLE source_aliases (sourceKey TEXT NOT NULL PRIMARY KEY, "
					+ "fingerprint TEXT NOT NULL, appId INTEGER NOT NULL, "
					+ "FOREIGN KEY(appId) REFERENCES apps(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
			db.execSQL("CREATE INDEX index_source_aliases_appId ON source_aliases(appId)");
		}
	};

	public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
		@Override public void migrate(SupportSQLiteDatabase db) {
			db.execSQL("CREATE TABLE folder_links (folder TEXT NOT NULL, document TEXT NOT NULL, "
					+ "uri TEXT NOT NULL, indexedTitle TEXT, PRIMARY KEY(folder, document))");
			db.execSQL("CREATE INDEX index_folder_links_document ON folder_links(document)");
		}
	};

	public static synchronized AppDatabase open(Context context, String dir) {
		return open(context, dir, null);
	}

	public static File catalogueFile(File dir) {
		File current = new File(dir, "abyssme.db");
		File legacy = new File(dir, "J2ME-apps.db");
		// Keep the legacy file and its WAL together. Never overwrite or merge two catalogs.
		return !current.exists() && legacy.isFile() ? legacy : current;
	}

	public static synchronized AppDatabase open(Context context, String dir, java.util.concurrent.Executor queryExecutor) {
		File database = catalogueFile(new File(dir));
		RoomDatabase.Builder<AppDatabase> builder = Room.databaseBuilder(
				context.getApplicationContext(),
				AppDatabase.class,
				database.getAbsolutePath())
				.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
				.enableMultiInstanceInvalidation();
		if (queryExecutor != null) builder.setQueryExecutor(queryExecutor);
		return builder.build();
	}
}
