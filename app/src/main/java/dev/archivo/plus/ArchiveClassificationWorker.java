package dev.archivo.plus;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONObject;

import java.io.IOException;

public final class ArchiveClassificationWorker extends Worker {
    public ArchiveClassificationWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull
    @Override public Result doWork() {
        ArchivoApp app = (ArchivoApp) getApplicationContext();
        String id = getInputData().getString("id");
        int revision = getInputData().getInt("revision", -1);
        if (!app.archive.enabled() || id == null || isStopped()) return Result.success();

        ArchiveEntry entry = app.archive.entries.find(id);
        if (entry == null || entry.revision != revision || !"pending".equals(entry.state)) {
            return Result.success();
        }

        byte[] image;
        try {
            image = entry.imageName == null ? null : ArchiveImages.forClassification(app.archive.imageFile(entry));
        } catch (IOException | RuntimeException unreadable) {
            app.archive.entries.fail(id, revision, "The image could not be prepared.");
            return Result.failure();
        }
        try {
            String bearer = app.chatGpt.bearer();
            String model = app.ai.getString("model", null);
            if (!app.archive.enabled() || model == null || isStopped()) return Result.success();
            JSONObject result = OpenAi.classify(bearer, model, entry.originalText, image);
            if (app.archive.enabled() && !isStopped()) {
                app.archive.entries.classify(id, revision, result.getString("title"),
                        result.getString("category"), nullable(result, "subject"), nullable(result, "creator"));
            }
            return Result.success();
        } catch (OpenAi.Failure failure) {
            if (failure.status >= 500 && getRunAttemptCount() < 2 && !isStopped()) return Result.retry();
            app.archive.entries.fail(id, revision, failure.getMessage());
        } catch (IOException failure) {
            if (getRunAttemptCount() < 2 && !isStopped()) return Result.retry();
            app.archive.entries.fail(id, revision, "Could not reach OpenAI. Try again when you are online.");
        } catch (Exception failure) {
            app.archive.entries.fail(id, revision, "Archivo could not apply the classification. Check your ChatGPT connection.");
        }
        return Result.failure();
    }

    private static String nullable(JSONObject result, String key) throws org.json.JSONException {
        return result.isNull(key) ? null : result.getString(key);
    }
}
