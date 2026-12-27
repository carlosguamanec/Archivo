package dev.archivo.plus;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.room.Room;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ArchivoApp extends Application {
    final ExecutorService disk = Executors.newSingleThreadExecutor();
    ChatGptSession chatGpt;
    ArchiveRepository archive;
    SharedPreferences ai;

    @Override public void onCreate() {
        super.onCreate();
        ai = getSharedPreferences("classification", MODE_PRIVATE);
        chatGpt = new ChatGptSession(new SessionStore(this));
        ArchiveDatabase database = Room.databaseBuilder(this, ArchiveDatabase.class, "archivo.db").build();
        archive = new ArchiveRepository(this, database.entries());
        disk.execute(archive::recover);
    }
}
