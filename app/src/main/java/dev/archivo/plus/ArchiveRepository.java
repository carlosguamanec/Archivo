package dev.archivo.plus;

import android.net.Uri;

import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ArchiveRepository {
    private static final String WORK_TAG = "archivo-classification";
    private static final long MAX_IMAGE_BYTES = 50L * 1024 * 1024;
    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"\\p{Cntrl}]+", Pattern.CASE_INSENSITIVE);
    private final ArchivoApp app;
    final ArchiveDatabase.Entries entries;
    private final File images;

    ArchiveRepository(ArchivoApp app, ArchiveDatabase.Entries entries) {
        this.app = app;
        this.entries = entries;
        images = new File(app.getNoBackupFilesDir(), "original-images");
    }

    ArchiveEntry saveText(String id, String text, boolean note) throws IOException {
        if (text == null || text.trim().isEmpty()) throw new IOException("There is no text to save.");
        ArchiveEntry entry = draft(id);
        entry.originalText = text;
        entry.url = note ? null : findUrl(text);
        entry.kind = note ? "note" : entry.url == null ? "text" : "link";
        String line = text.trim().split("\\R", 2)[0];
        if (entry.url != null && line.equals(entry.url)) line = Uri.parse(entry.url).getHost();
        entry.title = firstTitle(line, "Untitled");
        return insert(entry);
    }

    ArchiveEntry saveImage(String id, Uri uri, String caption) throws IOException {
        ArchiveEntry existing = entries.find(id);
        if (existing != null) return existing;
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("This image could not be read.");
        if (!images.exists() && !images.mkdirs()) throw new IOException("Archivo could not prepare its image storage.");
        ArchiveEntry entry = draft(id);
        entry.kind = "image";
        entry.title = firstTitle(caption, "Screenshot");
        entry.originalText = caption;
        entry.imageName = id + ".original";
        File temporary = new File(images, id + ".partial");
        File original = imageFile(entry);
        try {
            try (InputStream input = app.getContentResolver().openInputStream(uri);
                    FileOutputStream output = new FileOutputStream(temporary)) {
                if (input == null) throw new IOException("This image could not be read.");
                byte[] buffer = new byte[32 * 1024];
                long total = 0;
                for (int count; (count = input.read(buffer)) != -1;) {
                    total += count;
                    if (total > MAX_IMAGE_BYTES) throw new IOException("This image is larger than 50 MB.");
                    output.write(buffer, 0, count);
                }
                if (total == 0) throw new IOException("The shared image is empty.");
                output.getFD().sync();
            }
            // Check that Android can open the image before committing its original bytes.
            ArchiveImages.checkImage(temporary);
            Files.move(temporary.toPath(), original.toPath(), StandardCopyOption.ATOMIC_MOVE);
            try {
                return insert(entry);
            } catch (RuntimeException failure) {
                if (entries.find(id) == null) original.delete();
                throw failure;
            }
        } catch (SecurityException denied) {
            throw new IOException("The sending app did not grant access to this image.");
        } finally {
            temporary.delete();
        }
    }

    File imageFile(ArchiveEntry entry) {
        return new File(images, entry.imageName);
    }

    static String newId() {
        return UUID.randomUUID().toString();
    }

    private ArchiveEntry draft(String id) {
        ArchiveEntry entry = new ArchiveEntry();
        entry.id = id;
        entry.createdAt = System.currentTimeMillis();
        entry.category = ArchiveCategories.UNCATEGORIZED;
        entry.state = enabled() ? "pending" : "saved";
        return entry;
    }

    private ArchiveEntry insert(ArchiveEntry entry) {
        if (entries.insert(entry) == -1) return entries.find(entry.id);
        if ("pending".equals(entry.state)) schedule(entry);
        return entry;
    }

    boolean enabled() {
        return app.ai.getBoolean("enabled", false) && app.ai.contains("model");
    }

    void setEnabled(boolean enabled) {
        if (!app.ai.edit().putBoolean("enabled", enabled).commit()) {
            throw new IllegalStateException("Unable to save the classification setting.");
        }
        if (!enabled) {
            entries.pausePending();
            WorkManager.getInstance(app).cancelAllWorkByTag(WORK_TAG);
        }
    }

    void retry(String id) {
        if (enabled() && entries.queue(id) > 0) schedule(entries.find(id));
    }

    void recover() {
        File[] files = images.listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                if (name.endsWith(".partial")
                        || (name.endsWith(".original") && entries.find(name.substring(0, name.length() - 9)) == null)) {
                    file.delete();
                }
            }
        }
        if (enabled()) entries.pending().forEach(this::schedule);
        else entries.pausePending();
    }

    private void schedule(ArchiveEntry entry) {
        var input = new Data.Builder().putString("id", entry.id).putInt("revision", entry.revision).build();
        var constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
        var work = new OneTimeWorkRequest.Builder(ArchiveClassificationWorker.class)
                .setInputData(input).setConstraints(constraints).addTag(WORK_TAG).build();
        try {
            WorkManager.getInstance(app).enqueueUniqueWork(
                    "classify-" + entry.id + "-" + entry.revision, ExistingWorkPolicy.KEEP, work);
        } catch (IllegalStateException unavailable) {
            entries.fail(entry.id, entry.revision, "Could not queue classification. Try again later.");
        }
    }

    static String findUrl(String text) {
        Matcher matcher = URL.matcher(text);
        while (matcher.find()) {
            String candidate = matcher.group().replaceFirst("[.,;!\\])}]+$", "");
            Uri uri = Uri.parse(candidate);
            if (uri.getHost() != null && !uri.getHost().trim().isEmpty()) return candidate;
        }
        return null;
    }

    static String firstTitle(String text, String fallback) {
        if (text == null || text.trim().isEmpty()) return fallback;
        String title = text.trim().split("\\R", 2)[0].trim();
        return title.length() > 100 ? title.substring(0, title.offsetByCodePoints(0,
                Math.min(99, title.codePointCount(0, title.length())))) + "…" : title;
    }
}
