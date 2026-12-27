package dev.archivo.plus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;

public final class MainActivity extends Activity {
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private ArchivoApp app;
    private Button signIn;
    private Button chooseModel;
    private Button disconnect;
    private Switch automatic;
    private TextView model;
    private TextView status;
    private boolean connected;
    private boolean busy;
    private boolean rendering;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        app = (ArchivoApp) getApplication();
        createScreen();
        run("Checking ChatGPT connection…", () -> {
            boolean signedIn = app.chatGpt.hasSession();
            post(() -> {
                connected = signedIn;
                status.setText(signedIn ? "ChatGPT connected." : "Sign in to use your ChatGPT plan.");
            });
        });
    }

    private void createScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(20);
        content.setPadding(padding, padding, padding, padding);
        scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        button(content, "Back to library", this::finish);
        text(content, "Settings", 28);
        text(content, "Your archive is kept on this phone.", 16);
        signIn = button(content, "Sign in with ChatGPT", () ->
                run("Complete sign-in in your browser, then return to Archivo.", () -> {
                    app.chatGpt.signIn(this::openBrowser);
                    post(() -> {
                        connected = true;
                        status.setText("ChatGPT plan access granted.");
                    });
                }));
        chooseModel = button(content, "Choose ChatGPT model", () -> run("Loading models…", () -> {
            List<OpenAi.Model> models = OpenAi.models(app.chatGpt.bearer());
            post(() -> {
                status.setText("Choose a model that supports images.");
                new AlertDialog.Builder(this).setTitle("ChatGPT model")
                        .setItems(models.stream().map(item -> item.name).toArray(String[]::new),
                                (dialog, which) -> saveModel(models.get(which)))
                        .setNegativeButton("Cancel", null).show();
            });
        }));
        model = text(content, "", 15);

        automatic = new Switch(this);
        automatic.setText("Automatically classify new captures");
        content.addView(automatic);
        text(content, "When enabled, Archivo sends new capture text and resized image copies to OpenAI "
                + "in the background to suggest titles and categories. Original images stay on this phone.", 15);
        automatic.setOnCheckedChangeListener((button, enabled) -> {
            if (rendering) return;
            if (!enabled) {
                changeAutomatic(false);
            } else {
                new AlertDialog.Builder(this).setTitle("Enable automatic classification?")
                        .setMessage("Allow Archivo to send future captures to OpenAI in the background using your ChatGPT plan. You can turn this off here.")
                        .setPositiveButton("Enable", (dialog, which) -> changeAutomatic(true))
                        .setNegativeButton("Cancel", (dialog, which) -> updateControls())
                        .setOnCancelListener(dialog -> updateControls())
                        .show();
            }
        });

        status = text(content, "", 16);
        status.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        disconnect = button(content, "Disconnect ChatGPT", () -> run("Disconnecting ChatGPT…", () -> {
            app.disk.submit(() -> app.archive.setEnabled(false)).get();
            boolean revoked = app.chatGpt.disconnect();
            post(() -> {
                connected = false;
                status.setText(revoked ? "ChatGPT disconnected."
                        : "Local session cleared. Confirm remote removal in ChatGPT settings.");
            });
        }));
        button(content, "ChatGPT usage", () ->
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/settings/usage"))));
        setContentView(scroll);
    }

    private void saveModel(OpenAi.Model selected) {
        run("Saving model…", () -> {
            if (!app.ai.edit().putString("model", selected.slug).putString("modelName", selected.name).commit()) {
                throw new IOException("Could not save the model.");
            }
            post(() -> status.setText("Model selected."));
        });
    }

    private void changeAutomatic(boolean enabled) {
        run("Saving setting…", () -> {
            app.disk.submit(() -> app.archive.setEnabled(enabled)).get();
            post(() -> status.setText(enabled ? "New captures will be classified when online."
                    : "Automatic classification is off."));
        });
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

    private void updateControls() {
        rendering = true;
        automatic.setChecked(app.archive.enabled());
        rendering = false;
        automatic.setEnabled(!busy && (app.archive.enabled() || connected && app.ai.contains("model")));
        signIn.setEnabled(!busy && !connected);
        chooseModel.setEnabled(!busy && connected);
        disconnect.setEnabled(!busy && connected);
        String selected = app.ai.getString("modelName", null);
        model.setText(selected == null ? "Choose a model before enabling classification." : selected);
    }

    private void run(String message, Work work) {
        if (busy) return;
        busy = true;
        updateControls();
        status.setText(message);
        network.execute(() -> {
            try {
                work.execute();
            } catch (Exception failure) {
                String explanation = failure instanceof OpenAi.Failure ? failure.getMessage()
                        : "Archivo could not complete this operation. Check your connection and try again.";
                try {
                    boolean signedIn = app.chatGpt.hasSession();
                    post(() -> connected = signedIn);
                } catch (Exception ignored) {
                    // Keep the current controls if local session storage could not be read.
                }
                post(() -> status.setText(explanation));
            } finally {
                post(() -> {
                    busy = false;
                    updateControls();
                });
            }
        });
    }

    private void post(Runnable update) {
        runOnUiThread(() -> {
            if (!isDestroyed() && !isFinishing()) update.run();
        });
    }

    private TextView text(LinearLayout container, String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setPadding(0, dp(8), 0, dp(8));
        container.addView(view);
        return view;
    }

    private Button button(LinearLayout container, String label, Runnable action) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setOnClickListener(unused -> action.run());
        container.addView(view);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        network.shutdownNow();
    }

    private interface Work {
        void execute() throws Exception;
    }
}
