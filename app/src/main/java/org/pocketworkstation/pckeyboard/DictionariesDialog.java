package org.pocketworkstation.pckeyboard;

import android.app.Dialog;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Chooses the dictionaries (Typing settings): the ticked languages on top, in the user's
 * order by dragging, and the others below in alphabetical order.
 */
public class DictionariesDialog extends DialogFragment {
    private static final String STATE_LANGUAGES = "languages";
    private static final String STATE_TICKED = "ticked";

    /** All language codes in the order of the rows. */
    private ArrayList<String> mLanguages;
    /** How many of them are ticked; those are the first ones. */
    private int mTicked;
    /** The codes in alphabetical order of the names, and the names. */
    private List<String> mCodes;
    private String[] mNames;
    private ItemTouchHelper mDragging;

    /** What the languages are called in the settings, or a dash without any. */
    static String names(Context context, List<String> languages) {
        final String[] names = context.getResources().getStringArray(R.array.dictionary_entries);
        final List<String> codes = codes(context);
        final StringBuilder text = new StringBuilder();
        for (String language : languages) {
            if (text.length() > 0) text.append(", ");
            text.append(names[codes.indexOf(language)]);
        }
        return text.length() > 0 ? text.toString() : "\u2013";
    }

    private static List<String> codes(Context context) {
        return Arrays.asList(context.getResources().getStringArray(R.array.dictionary_values));
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle state) {
        final Context context = requireContext();
        mCodes = codes(context);
        mNames = context.getResources().getStringArray(R.array.dictionary_entries);
        if (state != null) {
            mLanguages = state.getStringArrayList(STATE_LANGUAGES);
            mTicked = state.getInt(STATE_TICKED);
        } else {
            mLanguages = new ArrayList<>(Dictionaries.chosen(
                    PreferenceManager.getDefaultSharedPreferences(context)));
            mTicked = mLanguages.size();
            for (String language : mCodes) {
                if (!mLanguages.contains(language)) mLanguages.add(language);
            }
        }

        final View content = LayoutInflater.from(context)
                .inflate(R.layout.dictionaries_dialog, null, false);
        final RecyclerView list = content.findViewById(R.id.dictionaries_list);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(new Adapter());
        list.addItemDecoration(new Divider(context));
        mDragging = new ItemTouchHelper(new Dragging());
        mDragging.attachToRecyclerView(list);
        return new AlertDialog.Builder(context)
                .setTitle(R.string.dictionaries_title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> Dictionaries.setChosen(
                        PreferenceManager.getDefaultSharedPreferences(context),
                        mLanguages.subList(0, mTicked)))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList(STATE_LANGUAGES, mLanguages);
        state.putInt(STATE_TICKED, mTicked);
    }

    /** Ticks or unticks the language of a row and returns the row's new position. */
    private int toggle(int position) {
        final boolean ticked = position < mTicked;
        final String language = mLanguages.remove(position);
        mTicked += ticked ? -1 : 1;
        // A ticked one goes to the end of the ticked ones, another one to its alphabetical place.
        int target = ticked ? mTicked : mTicked - 1;
        if (ticked) {
            final int place = mCodes.indexOf(language);
            while (target < mLanguages.size()
                    && mCodes.indexOf(mLanguages.get(target)) < place) target++;
        }
        mLanguages.add(target, language);
        return target;
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final CheckBox name = itemView.findViewById(R.id.dictionary_name);
        final View handle = itemView.findViewById(R.id.dictionary_handle);

        Row(View view) {
            super(view);
        }

        void setTicked(boolean ticked) {
            name.setChecked(ticked);
            handle.setVisibility(ticked ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Row> {
        @NonNull
        @Override
        @SuppressWarnings("ClickableViewAccessibility") // the handle only starts the dragging
        public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final Row row = new Row(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.dictionary_row, parent, false));
            row.name.setOnClickListener(v -> {
                final int position = row.getAdapterPosition();
                if (position < 0) return;
                final int target = toggle(position);
                row.setTicked(target < mTicked);
                notifyItemMoved(position, target);
            });
            // At once on the handle; elsewhere in the row with a long press.
            row.handle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) mDragging.startDrag(row);
                return false;
            });
            return row;
        }

        @Override
        public void onBindViewHolder(@NonNull Row row, int position) {
            row.name.setText(mNames[mCodes.indexOf(mLanguages.get(position))]);
            row.setTicked(position < mTicked);
        }

        @Override
        public int getItemCount() {
            return mLanguages.size();
        }
    }

    /** Drags the ticked rows, among themselves. */
    private final class Dragging extends ItemTouchHelper.SimpleCallback {
        Dragging() {
            super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
        }

        private boolean isTicked(RecyclerView.ViewHolder row) {
            final int position = row.getAdapterPosition();
            return position >= 0 && position < mTicked;
        }

        @Override
        public int getDragDirs(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder row) {
            return isTicked(row) ? super.getDragDirs(list, row) : 0;
        }

        @Override
        public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder from,
                @NonNull RecyclerView.ViewHolder to) {
            if (list.getAdapter() == null || !isTicked(from) || !isTicked(to)) return false;
            final int start = from.getAdapterPosition();
            final int end = to.getAdapterPosition();
            Collections.rotate(mLanguages.subList(Math.min(start, end), Math.max(start, end) + 1),
                    start < end ? -1 : 1);
            list.getAdapter().notifyItemMoved(start, end);
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder row, int direction) {}
    }

    /** A line between the ticked languages and the others. */
    private final class Divider extends RecyclerView.ItemDecoration {
        private final Drawable mLine;

        Divider(Context context) {
            final TypedArray a = context.obtainStyledAttributes(
                    new int[] {android.R.attr.listDivider});
            mLine = a.getDrawable(0);
            a.recycle();
        }

        @Override
        public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView list,
                @NonNull RecyclerView.State state) {
            if (mLine == null || mTicked == 0) return;
            final RecyclerView.ViewHolder first = list.findViewHolderForAdapterPosition(mTicked);
            if (first == null) return;
            final int top = first.itemView.getTop() + Math.round(first.itemView.getTranslationY());
            mLine.setBounds(0, top, list.getWidth(), top + Math.max(1, mLine.getIntrinsicHeight()));
            mLine.draw(canvas);
        }
    }
}
