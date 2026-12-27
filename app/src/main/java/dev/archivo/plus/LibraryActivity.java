package dev.archivo.plus;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class LibraryActivity extends ComponentActivity {
    private ArchivoApp app;
    private EditText search;
    private Spinner categories;
    private TextView empty;
    private List<ArchiveEntry> entries = List.of();
    private final List<ArchiveEntry> visible = new ArrayList<>();
    private ArrayAdapter<ArchiveEntry> rows;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        app = (ArchivoApp) getApplication();
        LinearLayout content = column();
        pad(content, 16);
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(dp(16) + bars.left, dp(16) + bars.top, dp(16) + bars.right, bars.bottom);
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        TextView title = label("Archivo", 30);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        button(header, "Settings", () -> startActivity(new Intent(this, MainActivity.class)));
        content.addView(header);
        button(content, "New note", this::writeNote);

        search = new EditText(this);
        search.setId(View.generateViewId());
        search.setSingleLine(true);
        search.setHint("Search your library");
        content.addView(search, new LinearLayout.LayoutParams(-1, -2));
        categories = new Spinner(this);
        categories.setContentDescription("Filter by category");
        List<String> filters = new ArrayList<>();
        filters.add("All categories");
        ArchiveCategories.ALL.forEach(category -> filters.add(ArchiveCategories.label(category)));
        categories.setAdapter(dropdown(filters));
        content.addView(categories, new LinearLayout.LayoutParams(-1, dp(48)));
        if (state != null) {
            search.setText(state.getString("search", ""));
            categories.setSelection(state.getInt("filter"));
        }

        empty = label("Share a screenshot or link, or write a note.", 16);
        empty.setPadding(0, dp(20), 0, dp(16));
        content.addView(empty);
        ListView list = new ListView(this);
        list.setDividerHeight(dp(1));
        rows = new ArrayAdapter<>(this, android.R.layout.simple_list_item_2, android.R.id.text1, visible) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                ArchiveEntry entry = getItem(position);
                ((TextView) row.findViewById(android.R.id.text1)).setText(entry.title);
                ((TextView) row.findViewById(android.R.id.text2)).setText(rowSummary(entry));
                return row;
            }
        };
        list.setAdapter(rows);
        list.setOnItemClickListener((parent, row, position, id) -> openEntry(visible.get(position).id));
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(content);
        content.setFocusableInTouchMode(true);
        content.requestFocus();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { render(); }
            @Override public void afterTextChanged(Editable value) {}
        });
        categories.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                render();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        app.archive.entries.observe().observe(this, items -> {
            entries = items;
            render();
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("search", search.getText().toString());
        state.putInt("filter", categories.getSelectedItemPosition());
    }

    private void render() {
        int filter = categories.getSelectedItemPosition();
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for (ArchiveEntry entry : entries) {
            if (filter > 0 && !ArchiveCategories.ALL.get(filter - 1).equals(entry.category)) continue;
            if (query.isEmpty() || matches(entry, query)) visible.add(entry);
        }
        rows.notifyDataSetChanged();
        empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(entries.isEmpty() ? "Share a screenshot or link, or write a note." : "No matching items.");
    }

    private static boolean matches(ArchiveEntry entry, String query) {
        return contains(entry.title, query) || contains(entry.originalText, query) || contains(entry.url, query)
                || contains(entry.subject, query) || contains(entry.creator, query);
    }

    private static boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private static String rowSummary(ArchiveEntry entry) {
        String category = ArchiveCategories.label(entry.category);
        if ("pending".equals(entry.state)) return category + " · Waiting for AI";
        if ("attention".equals(entry.state)) return category + " · Needs attention";
        if (entry.creator != null) return category + " · " + entry.creator;
        if (entry.url != null) return category + " · " + Uri.parse(entry.url).getHost();
        return category;
    }

    private void writeNote() {
        EditText note = new EditText(this);
        note.setHint("Write a note");
        note.setMinLines(4);
        LinearLayout body = column();
        pad(body, 16);
        body.addView(note);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("New note").setView(body)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String original = note.getText().toString();
            if (original.trim().isEmpty()) {
                note.setError("Write something first.");
                return;
            }
            view.setEnabled(false);
            String id = ArchiveRepository.newId();
            app.disk.execute(() -> {
                try {
                    app.archive.saveText(id, original, true);
                    runOnUiThread(dialog::dismiss);
                } catch (Exception failure) {
                    runOnUiThread(() -> {
                        view.setEnabled(true);
                        note.setError("Archivo could not save the note.");
                    });
                }
            });
        }));
        dialog.show();
    }

    private void openEntry(String id) {
        app.disk.execute(() -> {
            ArchiveEntry entry = app.archive.entries.find(id);
            if (entry == null) return;
            android.graphics.Bitmap image = null;
            if (entry.imageName != null) {
                try {
                    image = ArchiveImages.preview(app.archive.imageFile(entry), 1800);
                } catch (Exception ignored) {
                    // The original record and any accompanying text remain usable.
                }
            }
            android.graphics.Bitmap preview = image;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) showEntry(entry, preview);
            });
        });
    }

    private void showEntry(ArchiveEntry entry, android.graphics.Bitmap bitmap) {
        LinearLayout details = column();
        pad(details, 16);
        details.addView(label(rowSummary(entry), 16));
        if (entry.subject != null && !Objects.equals(entry.subject, entry.title)) {
            details.addView(label(entry.subject, 17));
        }

        if (bitmap != null) {
            ImageView preview = new ImageView(this);
            preview.setImageBitmap(bitmap);
            preview.setAdjustViewBounds(true);
            preview.setContentDescription("Saved original image");
            details.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        } else if (entry.imageName != null) {
            details.addView(label("The image preview could not be loaded.", 16));
        }
        if (entry.originalText != null && !entry.originalText.isEmpty()) {
            TextView original = label(entry.originalText, 16);
            original.setTextIsSelectable(true);
            details.addView(original);
        }
        if (entry.url != null) button(details, "Open link", () -> openLink(entry.url));
        if (entry.error != null) details.addView(label(entry.error, 15));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(details);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(entry.title).setView(scroll)
                .setNegativeButton("Close", null).setPositiveButton("Edit", (d, which) -> edit(entry)).create();
        if ("saved".equals(entry.state) || "attention".equals(entry.state)) {
            button(details, "Classify with ChatGPT", () -> {
                if (!app.archive.enabled()) {
                    Toast.makeText(this, "Enable automatic classification in Settings first.", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(this, MainActivity.class));
                    return;
                }
                app.disk.execute(() -> app.archive.retry(entry.id));
                dialog.dismiss();
            });
        }
        dialog.show();
    }

    private void edit(ArchiveEntry entry) {
        LinearLayout form = column();
        pad(form, 16);
        EditText title = new EditText(this);
        title.setSingleLine();
        title.setHint("Title");
        title.setText(entry.title);
        form.addView(title);
        Spinner category = new Spinner(this);
        category.setContentDescription("Category");
        category.setAdapter(dropdown(ArchiveCategories.ALL.stream().map(ArchiveCategories::label)
                .collect(java.util.stream.Collectors.toList())));
        category.setSelection(Math.max(0, ArchiveCategories.ALL.indexOf(entry.category)));
        form.addView(category);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Edit item").setView(form)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String titleValue = title.getText().toString().trim();
            if (titleValue.isEmpty() || titleValue.length() > 240) {
                title.setError("Enter a title of 1 to 240 characters.");
                return;
            }
            String categoryValue = ArchiveCategories.ALL.get(category.getSelectedItemPosition());
            view.setEnabled(false);
            app.disk.execute(() -> {
                try {
                    app.archive.entries.correct(entry.id, titleValue, categoryValue);
                    runOnUiThread(dialog::dismiss);
                } catch (RuntimeException failure) {
                    runOnUiThread(() -> {
                        title.setError("Archivo could not update this item.");
                        view.setEnabled(true);
                    });
                }
            });
        }));
        dialog.show();
    }

    private ArrayAdapter<String> dropdown(List<String> values) {
        var adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url).normalizeScheme()));
        } catch (ActivityNotFoundException failure) {
            Toast.makeText(this, "No browser is available.", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        return view;
    }

    private void button(LinearLayout parent, String text, Runnable action) {
        Button view = new Button(this);
        view.setText(text);
        view.setAllCaps(false);
        view.setOnClickListener(unused -> action.run());
        parent.addView(view);
    }

    private void pad(View view, int size) {
        int padding = dp(size);
        view.setPadding(padding, padding, padding, padding);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
