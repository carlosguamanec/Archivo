package dev.archivo.plus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;

public final class MainActivity extends Activity {
    private static final int IMAGE_REQUEST = 201;
    private static final int MAX_IMAGE_EDGE = 1600;
    private static final int BACKGROUND = Color.rgb(248, 247, 242);
    private static final int INK = Color.rgb(33, 45, 40);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private ChatGptSession session;
    private Button signIn;
    private Button loadModels;
    private Button sample;
    private Button chooseImage;
    private Button classify;
    private Button disconnect;
    private Spinner models;
    private TextView status;
    private TextView result;
    private ImageView preview;
    private Bitmap image;
    private boolean busy;
    private boolean connected;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        session = new ChatGptSession(new SessionStore(this));
        createScreen();
        displayImage(sampleImage());
        run("Checking ChatGPT connection…", () -> {
            boolean signedIn = session.hasSession();
            post(() -> {
                connected = signedIn;
                status.setText(signedIn ? "ChatGPT connected. Load your plan’s models to continue."
                        : "Sign in to try your ChatGPT plan.");
            });
        });
    }

    private void createScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(22);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        content.setPadding(padding, padding, padding, padding);
        scroll.addView(content);

        TextView title = text(content, "Archivo", 34);
        title.setTypeface(Typeface.SERIF, Typeface.NORMAL);
        text(content, "Test one image with your ChatGPT plan.", 16);
        signIn = button(content, "Sign in with ChatGPT", () -> run("Complete sign-in in your browser, then return to Archivo.", () -> {
            session.signIn(this::openBrowser);
            post(() -> {
                connected = true;
                status.setText("ChatGPT plan access granted. Load your models to continue.");
            });
        }));
        loadModels = button(content, "Load ChatGPT models", () -> run("Loading models for your ChatGPT plan…", () -> {
            List<OpenAi.Model> available = OpenAi.models(session.bearer());
            post(() -> {
                ArrayAdapter<OpenAi.Model> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, available);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                models.setAdapter(adapter);
                status.setText("Choose an image-capable model, then classify the image.");
            });
        }));
        models = new Spinner(this);
        models.setContentDescription("ChatGPT model");
        content.addView(models, new LinearLayout.LayoutParams(-1, dp(48)));

        preview = new ImageView(this);
        preview.setContentDescription("Image selected for classification");
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        content.addView(preview, new LinearLayout.LayoutParams(-1, dp(195)));
        sample = button(content, "Use test screenshot", () -> displayImage(sampleImage()));
        chooseImage = button(content, "Choose another image", this::openImagePicker);
        text(content, "Classify sends the image shown above to OpenAI. The included sample is fictional.", 14);
        classify = button(content, "Classify image", () -> {
            OpenAi.Model model = (OpenAi.Model) models.getSelectedItem();
            Bitmap submitted = image;
            result.setText("");
            run("Classifying with " + model.name + "…", () -> {
                ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
                if (!submitted.compress(Bitmap.CompressFormat.JPEG, 90, jpeg)) {
                    throw new OpenAi.Failure("The selected image could not be encoded.");
                }
                JSONObject classification = OpenAi.classify(session.bearer(), model, jpeg.toByteArray());
                String display = render(classification);
                post(() -> {
                    result.setText(display);
                    status.setText("OpenAI completed a schema-validated response.");
                });
            });
        });
        status = text(content, "", 16);
        status.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        result = text(content, "", 18);

        disconnect = button(content, "Disconnect this session", () -> run("Disconnecting your ChatGPT session…", () -> {
            boolean revoked = session.disconnect();
            post(() -> {
                connected = false;
                models.setAdapter(null);
                result.setText("");
                status.setText(revoked ? "ChatGPT session disconnected."
                        : "Local session cleared. Confirm remote removal in ChatGPT settings.");
            });
        }));
        button(content, "ChatGPT usage and connected apps",
                () -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/settings/usage"))));
        setContentView(scroll);
    }

    private void openBrowser(String url) {
        FutureTask<Void> launch = new FutureTask<>(() -> {
            if (isDestroyed() || isFinishing()) throw new IOException("Archivo is closing.");
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            return null;
        });
        runOnUiThread(launch);
        try {
            launch.get();
        } catch (InterruptedException interrupted) {
            launch.cancel(false);
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        } catch (java.util.concurrent.ExecutionException failed) {
            throw new IllegalStateException(failed.getCause());
        }
    }

    private void openImagePicker() {
        Intent choose = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try {
            startActivityForResult(choose, IMAGE_REQUEST);
        } catch (android.content.ActivityNotFoundException missing) {
            status.setText("This device does not have an image picker. Use the test screenshot.");
        }
    }

    @Override protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if (request != IMAGE_REQUEST || code != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        run("Preparing the selected image…", () -> {
            Bitmap decoded = readImage(uri);
            post(() -> {
                displayImage(decoded);
                status.setText("Image ready. Tap Classify image to send it.");
            });
        });
    }

    private Bitmap readImage(Uri uri) throws Exception {
        if (!"content".equals(uri.getScheme())) throw new OpenAi.Failure("The picker returned an unsupported image URI.");
        var source = android.graphics.ImageDecoder.createSource(getContentResolver(), uri);
        try {
            return android.graphics.ImageDecoder.decodeBitmap(source, (decoder, info, unused) -> {
                decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                var size = info.getSize();
                int edge = Math.max(size.getWidth(), size.getHeight());
                if (edge > MAX_IMAGE_EDGE) {
                    double scale = (double) MAX_IMAGE_EDGE / edge;
                    decoder.setTargetSize(Math.max(1, (int) (size.getWidth() * scale)),
                            Math.max(1, (int) (size.getHeight() * scale)));
                }
            });
        } catch (IOException | SecurityException failure) {
            throw new OpenAi.Failure("This image could not be opened. Choose a different image.");
        }
    }

    private static Bitmap sampleImage() {
        Bitmap bitmap = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(239, 238, 230));
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(45, 40, 915, 500, 28, 28, paint);
        paint.setColor(INK);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        paint.setTextSize(29);
        canvas.drawText("Fixture Radio", 88, 108, paint);
        paint.setTypeface(Typeface.SANS_SERIF);
        paint.setTextSize(33);
        canvas.drawText("My song recommendation for today:", 88, 211, paint);
        paint.setTextSize(57);
        paint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        canvas.drawText("Paper Satellites", 88, 310, paint);
        paint.setTextSize(39);
        paint.setTypeface(Typeface.SANS_SERIF);
        canvas.drawText("by The Lantern Maps", 88, 379, paint);
        paint.setTextSize(24);
        canvas.drawText("FICTIONAL TEST SCREENSHOT", 88, 454, paint);
        return bitmap;
    }

    private void displayImage(Bitmap bitmap) {
        image = bitmap;
        preview.setImageBitmap(bitmap);
        result.setText("");
        updateControls();
    }

    private void updateControls() {
        signIn.setEnabled(!busy && !connected);
        loadModels.setEnabled(!busy && connected);
        models.setEnabled(!busy && models.getCount() > 0);
        sample.setEnabled(!busy);
        chooseImage.setEnabled(!busy);
        classify.setEnabled(!busy && connected && image != null && models.getCount() > 0);
        disconnect.setEnabled(!busy && connected);
    }

    private void run(String message, Work work) {
        if (busy) return;
        busy = true;
        updateControls();
        status.setText(message);
        executor.execute(() -> {
            try {
                work.execute();
            } catch (Exception failure) {
                String explanation = describe(failure);
                boolean stillConnected = connected;
                try {
                    stillConnected = session.hasSession();
                } catch (Exception ignored) {
                    // Keep the current UI state if Android storage is temporarily unavailable.
                }
                boolean verifiedState = stillConnected;
                post(() -> {
                    connected = verifiedState;
                    if (!connected) models.setAdapter(null);
                    status.setText(explanation);
                });
            } finally {
                post(() -> {
                    busy = false;
                    updateControls();
                });
            }
        });
    }

    private static String describe(Exception failure) {
        if (failure instanceof OpenAi.Failure) return failure.getMessage();
        if (failure.getCause() instanceof android.content.ActivityNotFoundException) {
            return "Archivo could not open a system browser.";
        }
        if (failure instanceof IOException) return "Could not complete the request. Check your connection and try again.";
        if (failure instanceof JSONException) return "OpenAI returned an unexpected response for this operation.";
        return "Archivo could not finish this operation. Try again.";
    }

    private void post(Runnable update) {
        runOnUiThread(() -> {
            if (!isDestroyed() && !isFinishing()) update.run();
        });
    }

    private static String render(JSONObject value) throws JSONException {
        StringBuilder text = new StringBuilder(value.getString("title"));
        text.append("\nCategory  ").append(value.getString("category"));
        text.append("\nSubject  ").append(value.isNull("subject") ? "—" : value.getString("subject"));
        text.append("\nCreator  ").append(value.isNull("creator") ? "—" : value.getString("creator"));
        return text.toString();
    }

    private TextView text(LinearLayout container, String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(INK);
        view.setPadding(0, dp(8), 0, dp(8));
        container.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private Button button(LinearLayout container, String label, Runnable action) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setOnClickListener(unused -> action.run());
        container.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private interface Work {
        void execute() throws Exception;
    }
}
