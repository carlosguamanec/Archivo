package dev.archivo.plus;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RoomDatabase;

import java.util.List;

@Database(entities = ArchiveEntry.class, version = 1, exportSchema = false)
public abstract class ArchiveDatabase extends RoomDatabase {
    public abstract Entries entries();

    @Dao
    public interface Entries {
        @Insert(onConflict = OnConflictStrategy.IGNORE)
        long insert(ArchiveEntry entry);

        @Query("SELECT * FROM entries ORDER BY createdAt DESC, id DESC")
        LiveData<List<ArchiveEntry>> observe();

        @Query("SELECT * FROM entries WHERE id = :id")
        ArchiveEntry find(String id);

        @Query("SELECT * FROM entries WHERE state = 'pending'")
        List<ArchiveEntry> pending();

        @Query("UPDATE entries SET state = 'saved', revision = revision + 1 WHERE state = 'pending'")
        void pausePending();

        @Query("UPDATE entries SET state = 'pending', error = NULL, revision = revision + 1 WHERE id = :id AND state IN ('saved','attention')")
        int queue(String id);

        @Query("UPDATE entries SET title = :title, category = :category, state = 'manual', error = NULL, revision = revision + 1 WHERE id = :id")
        void correct(String id, String title, String category);

        @Query("UPDATE entries SET title = :title, category = :category, subject = :subject, creator = :creator, state = 'classified', error = NULL WHERE id = :id AND state = 'pending' AND revision = :revision")
        void classify(String id, int revision, String title, String category, String subject, String creator);

        @Query("UPDATE entries SET state = 'attention', error = :error WHERE id = :id AND state = 'pending' AND revision = :revision")
        void fail(String id, int revision, String error);
    }
}
