package org.pocketworkstation.pckeyboard;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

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
 * Chooses the dictionaries (Typing settings): the user's own languages stay on top, sorted by
 * dragging, and the others scroll below in alphabetical order. A button adds or removes a
 * language. Without any, the language of the keyboard layout is used.
 */
public class DictionariesDialog extends DialogFragment {
    private static final String STATE_OWN = "own";
    private static final int ROW_HEIGHT_DP = 48; // as in dictionary_row.xml
    /** About what the title, the hint, the buttons and the margins of the dialog need. */
    private static final int DIALOG_FRAME_DP = 250;

    /** The codes of the user's own languages, the preferred first. */
    private ArrayList<String> mOwn;
    /** The codes of the other ones, in alphabetical order of the names. */
    private final List<String> mOthers = new ArrayList<>();
    /** All codes in alphabetical order of the names, and the names. */
    private List<String> mCodes;
    private String[] mNames;
    private TextView mHint;
    private RecyclerView mOwnList;
    private RecyclerView mOthersList;
    private ItemTouchHelper mDragging;

    /** What the languages are called in the settings; without any, what is used then. */
    static String names(Context context, List<String> languages) {
        if (languages.isEmpty()) return context.getString(R.string.dictionary_follow_layout);
        final String[] names = context.getResources().getStringArray(R.array.dictionary_entries);
        final List<String> codes = codes(context);
        final StringBuilder text = new StringBuilder();
        for (String language : languages) {
            if (text.length() > 0) text.append(", ");
            text.append(names[codes.indexOf(language)]);
        }
        return text.toString();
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
        mOwn = state != null ? state.getStringArrayList(STATE_OWN)
                : new ArrayList<>(Dictionaries.chosen(
                        PreferenceManager.getDefaultSharedPreferences(context)));
        mOthers.addAll(mCodes);
        mOthers.removeAll(mOwn);

        final View content = LayoutInflater.from(context)
                .inflate(R.layout.dictionaries_dialog, null, false);
        mHint = content.findViewById(R.id.dictionaries_hint);
        mOwnList = content.findViewById(R.id.dictionaries_own);
        mOwnList.setLayoutManager(new LinearLayoutManager(context) {
            @Override
            public boolean isAutoMeasureEnabled() {
                // The height is set in showOwn(). Measuring the rows early could leave them
                // as narrow as their text, with the handles right behind it.
                return false;
            }
        });
        mOwnList.setHasFixedSize(true); // goes with it, or added and removed rows aren't drawn
        mOwnList.setAdapter(new Adapter(mOwn, true));
        mDragging = new ItemTouchHelper(new Dragging());
        mDragging.attachToRecyclerView(mOwnList);
        mOthersList = content.findViewById(R.id.dictionaries_others);
        mOthersList.setLayoutManager(new LinearLayoutManager(context));
        mOthersList.setAdapter(new Adapter(mOthers, false));
        showOwn();
        return new AlertDialog.Builder(context)
                .setTitle(R.string.dictionaries_title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> Dictionaries.setChosen(
                        PreferenceManager.getDefaultSharedPreferences(context), mOwn))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList(STATE_OWN, mOwn);
    }

    /** Fits the hint and the height of the upper list to the number of own languages. */
    private void showOwn() {
        mHint.setText(mOwn.isEmpty()
                ? R.string.dictionary_follow_layout : R.string.dictionaries_hint);
        // At most half of the room, so the others stay in reach; with more, it scrolls too.
        final int room = getResources().getConfiguration().screenHeightDp - DIALOG_FRAME_DP;
        final int rows = Math.min(mOwn.size(), Math.max(1, room / 2 / ROW_HEIGHT_DP));
        final ViewGroup.LayoutParams params = mOwnList.getLayoutParams();
        params.height = Math.round(
                rows * ROW_HEIGHT_DP * getResources().getDisplayMetrics().density);
        mOwnList.setLayoutParams(params);
    }

    /** Puts a language at the end of the own ones. */
    private void add(int position) {
        mOwn.add(mOthers.remove(position));
        mOthersList.getAdapter().notifyItemRemoved(position);
        mOwnList.getAdapter().notifyItemInserted(mOwn.size() - 1);
        mOwnList.scrollToPosition(mOwn.size() - 1);
        showOwn();
    }

    /** Puts an own language back to its alphabetical place among the others. */
    private void remove(int position) {
        final String language = mOwn.remove(position);
        final int place = mCodes.indexOf(language);
        int target = 0;
        while (target < mOthers.size() && mCodes.indexOf(mOthers.get(target)) < place) target++;
        mOthers.add(target, language);
        mOwnList.getAdapter().notifyItemRemoved(position);
        mOthersList.getAdapter().notifyItemInserted(target);
        showOwn();
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView name = itemView.findViewById(R.id.dictionary_name);
        final ImageButton button = itemView.findViewById(R.id.dictionary_button);
        final View handle = itemView.findViewById(R.id.dictionary_handle);

        Row(View view) {
            super(view);
        }
    }

    /** The rows of one of the two lists. */
    private final class Adapter extends RecyclerView.Adapter<Row> {
        private final List<String> mLanguages;
        private final boolean mIsOwn;

        Adapter(List<String> languages, boolean isOwn) {
            mLanguages = languages;
            mIsOwn = isOwn;
        }

        @NonNull
        @Override
        @SuppressWarnings("ClickableViewAccessibility") // the handle only starts the dragging
        public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final Row row = new Row(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.dictionary_row, parent, false));
            row.button.setImageResource(mIsOwn ? R.drawable.ic_remove : R.drawable.ic_add);
            row.button.setOnClickListener(v -> {
                final int position = row.getAdapterPosition();
                if (position < 0) return; // on its way out
                if (mIsOwn) remove(position); else add(position);
            });
            if (mIsOwn) {
                // At once on the handle; elsewhere in the row with a long press.
                row.handle.setOnTouchListener((v, event) -> {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) mDragging.startDrag(row);
                    return false;
                });
            } else {
                row.handle.setVisibility(View.GONE);
            }
            return row;
        }

        @Override
        public void onBindViewHolder(@NonNull Row row, int position) {
            final String name = mNames[mCodes.indexOf(mLanguages.get(position))];
            row.name.setText(name);
            row.button.setContentDescription((mIsOwn ? "\u2212 " : "+ ") + name);
        }

        @Override
        public int getItemCount() {
            return mLanguages.size();
        }
    }

    /** Sorts the user's own languages. */
    private final class Dragging extends ItemTouchHelper.SimpleCallback {
        Dragging() {
            super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
        }

        @Override
        public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder from,
                @NonNull RecyclerView.ViewHolder to) {
            final int start = from.getAdapterPosition();
            final int end = to.getAdapterPosition();
            if (start < 0 || end < 0) return false;
            Collections.rotate(mOwn.subList(Math.min(start, end), Math.max(start, end) + 1),
                    start < end ? -1 : 1);
            mOwnList.getAdapter().notifyItemMoved(start, end);
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder row, int direction) {}
    }
}
