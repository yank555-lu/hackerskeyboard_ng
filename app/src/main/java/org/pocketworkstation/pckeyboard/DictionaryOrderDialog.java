package org.pocketworkstation.pckeyboard;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Puts the ticked dictionaries in the user's order, by dragging (Typing settings). */
final class DictionaryOrderDialog {
    private DictionaryOrderDialog() {}

    static void show(Context context) {
        final List<String> languages = Dictionaries.chosen(
                PreferenceManager.getDefaultSharedPreferences(context));
        final View content = LayoutInflater.from(context)
                .inflate(R.layout.dictionary_order, null, false);
        final RecyclerView list = content.findViewById(R.id.dictionary_order_list);
        list.setLayoutManager(new LinearLayoutManager(context));
        final ItemTouchHelper dragging = new ItemTouchHelper(new Dragging(languages));
        list.setAdapter(new Adapter(languages, names(context, languages), dragging));
        dragging.attachToRecyclerView(list);
        new AlertDialog.Builder(context)
                .setTitle(R.string.dictionary_order)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (dialog, which) ->
                        PreferenceManager.getDefaultSharedPreferences(context).edit()
                                .putString(Dictionaries.PREF_ORDER, String.join(",", languages))
                                .apply())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** What the languages are called in the settings. */
    static List<String> names(Context context, List<String> languages) {
        final String[] names = context.getResources().getStringArray(R.array.dictionary_entries);
        final List<String> codes = Arrays.asList(
                context.getResources().getStringArray(R.array.dictionary_values));
        final List<String> result = new ArrayList<>();
        for (String language : languages) result.add(names[codes.indexOf(language)]);
        return result;
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView name = itemView.findViewById(R.id.dictionary_order_name);

        Row(View view) {
            super(view);
        }
    }

    /** The rows. The dragged order is kept in the list of language codes. */
    private static final class Adapter extends RecyclerView.Adapter<Row> {
        private final List<String> mLanguages;
        private final List<String> mCodes; // as at the start, like mNames
        private final List<String> mNames;
        private final ItemTouchHelper mDragging;

        Adapter(List<String> languages, List<String> names, ItemTouchHelper dragging) {
            mLanguages = languages;
            mCodes = new ArrayList<>(languages);
            mNames = names;
            mDragging = dragging;
        }

        @NonNull
        @Override
        @SuppressWarnings("ClickableViewAccessibility") // the handle only starts the dragging
        public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final Row row = new Row(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.dictionary_order_row, parent, false));
            // At once on the handle; elsewhere in the row with a long press.
            row.itemView.findViewById(R.id.dictionary_order_handle).setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) mDragging.startDrag(row);
                return false;
            });
            return row;
        }

        @Override
        public void onBindViewHolder(@NonNull Row row, int position) {
            row.name.setText(mNames.get(mCodes.indexOf(mLanguages.get(position))));
        }

        @Override
        public int getItemCount() {
            return mLanguages.size();
        }
    }

    private static final class Dragging extends ItemTouchHelper.SimpleCallback {
        private final List<String> mLanguages;

        Dragging(List<String> languages) {
            super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
            mLanguages = languages;
        }

        @Override
        public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder from,
                @NonNull RecyclerView.ViewHolder to) {
            final int start = from.getBindingAdapterPosition();
            final int end = to.getBindingAdapterPosition();
            if (start < 0 || end < 0 || list.getAdapter() == null) return false;
            Collections.rotate(mLanguages.subList(Math.min(start, end), Math.max(start, end) + 1),
                    start < end ? -1 : 1);
            list.getAdapter().notifyItemMoved(start, end);
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder row, int direction) {}
    }
}
