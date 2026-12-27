package dev.archivo.plus;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

public final class ShareActivity extends Activity {
    private String entryId;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView progress = new TextView(this);
        progress.setGravity(android.view.Gravity.CENTER);
        progress.setText("Saving to Archivo…");
        setContentView(progress);
        ArchivoApp app = (ArchivoApp) getApplication();
        entryId = state == null ? ArchiveRepository.newId() : state.getString("entryId", ArchiveRepository.newId());
        Intent share = getIntent();
        Uri image;
        String text;
        String type = share.getType();
        try {
            if (!Intent.ACTION_SEND.equals(share.getAction()) || type == null) {
                throw new IllegalArgumentException();
            }
            CharSequence original = share.getCharSequenceExtra(Intent.EXTRA_TEXT);
            text = original == null ? null : original.toString();
            if (type.startsWith("image/")) {
                // getParcelableExtra's typed overload requires Android 13.
                @SuppressWarnings("deprecation")
                Uri stream = share.getParcelableExtra(Intent.EXTRA_STREAM);
                image = stream != null ? stream : share.getClipData() == null || share.getClipData().getItemCount() == 0
                        ? null : share.getClipData().getItemAt(0).getUri();
                if (image == null) throw new IllegalArgumentException();
            } else if ("text/plain".equals(type)) {
                image = null;
            } else {
                throw new IllegalArgumentException();
            }
        } catch (RuntimeException malformed) {
            messageAndClose("Archivo could not read this share.");
            return;
        }

        app.disk.execute(() -> {
            try {
                if (image == null) app.archive.saveText(entryId, text, false);
                else app.archive.saveImage(entryId, image, text);
                runOnUiThread(() -> messageAndClose("Saved to Archivo"));
            } catch (IOException failure) {
                runOnUiThread(() -> messageAndClose(failure.getMessage()));
            } catch (RuntimeException failure) {
                runOnUiThread(() -> messageAndClose("Archivo could not save this item."));
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("entryId", entryId);
    }

    private void messageAndClose(String message) {
        if (isDestroyed()) return;
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        finish();
    }
}
