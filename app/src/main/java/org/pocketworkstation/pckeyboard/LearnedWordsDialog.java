/*
 * Copyright (C) 2026 Jean-Pierre Rasquin
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */

package org.pocketworkstation.pckeyboard;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shows the words the keyboard is learning (Typing settings); a button takes a word off the list.
 * Words typed often enough are no longer here but in Android's personal dictionary, which the
 * third button opens.
 */
public class LearnedWordsDialog extends DialogFragment {
    private static final String STATE_REMOVED = "removed";

    private List<LearnedWord> mWords;
    /** What to delete with OK. */
    private ArrayList<LearnedWord> mRemoved;

    @NonNull
    @Override
    @SuppressWarnings({"deprecation", "unchecked"}) // getSerializable: the new one needs Android 13
    public Dialog onCreateDialog(Bundle state) {
        final Context context = requireContext();
        mRemoved = state != null ? (ArrayList<LearnedWord>) state.getSerializable(STATE_REMOVED)
                : new ArrayList<>();
        mWords = AutoDictionary.words(context);
        final boolean none = mWords.isEmpty();
        mWords.removeAll(mRemoved);
        final Collator order = Collator.getInstance(locale());
        mWords.sort((a, b) -> order.compare(a.word, b.word));

        final View content = LayoutInflater.from(context)
                .inflate(R.layout.learned_words_dialog, null, false);
        final TextView hint = content.findViewById(R.id.learned_words_hint);
        hint.setText(none ? getString(R.string.learned_words_none, getString(R.string.auto_complete))
                : getString(R.string.learned_words_hint));
        final RecyclerView list = content.findViewById(R.id.learned_words_list);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(new Adapter());
        return new AlertDialog.Builder(context)
                .setTitle(R.string.learned_words_title)
                .setView(content)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> delete(context))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.personal_dictionary, (dialog, which) -> {
                    delete(context);
                    try {
                        startActivity(new Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS));
                    } catch (ActivityNotFoundException e) {
                        // This device has no page for it.
                    }
                })
                .create();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putSerializable(STATE_REMOVED, mRemoved);
    }

    private Locale locale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private void delete(Context context) {
        if (mRemoved.isEmpty()) return;
        final Context app = context.getApplicationContext();
        LatinIMEUtil.runInBackground(() -> {
            AutoDictionary.remove(app, mRemoved);
            UserBigramDictionary.remove(app, mRemoved);
            app.getMainExecutor().execute(LatinIME::reloadWords);
        });
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView word = itemView.findViewById(R.id.learned_word);
        final TextView language = itemView.findViewById(R.id.learned_word_language);
        final ImageButton button = itemView.findViewById(R.id.learned_word_button);

        Row(View view) {
            super(view);
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Row> {
        @NonNull
        @Override
        public Row onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            final Row row = new Row(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.learned_word_row, parent, false));
            row.button.setOnClickListener(v -> {
                final int position = row.getAdapterPosition();
                if (position < 0) return; // on its way out
                mRemoved.add(mWords.remove(position));
                notifyItemRemoved(position);
            });
            return row;
        }

        @Override
        public void onBindViewHolder(@NonNull Row row, int position) {
            final LearnedWord word = mWords.get(position);
            row.word.setText(word.word);
            row.language.setText(Locale.forLanguageTag(word.locale.replace('_', '-'))
                    .getDisplayName(locale()));
            row.button.setContentDescription("\u2212 " + word.word);
        }

        @Override
        public int getItemCount() {
            return mWords.size();
        }
    }
}
