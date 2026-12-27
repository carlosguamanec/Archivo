package dev.archivo.plus;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "entries")
public class ArchiveEntry {
    @PrimaryKey @NonNull public String id = "";
    @NonNull public String kind = "";
    @NonNull public String title = "";
    @NonNull public String category = "";
    @NonNull public String state = "";
    public long createdAt;
    public int revision;
    public String originalText;
    public String url;
    public String imageName;
    public String subject;
    public String creator;
    public String error;
}
