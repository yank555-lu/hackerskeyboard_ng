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

import android.content.Context;
import android.text.method.PasswordTransformationMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.util.function.Consumer;

/** Asks for the password of the encrypted backups ({@link SettingsBackupFragment}). */
final class BackupPasswordDialog {
    private BackupPasswordDialog() {}

    /** A new password, typed twice: a typing mistake would lock the backups for good. */
    static void askNew(Context context, Consumer<String> onPassword) {
        show(context, R.string.backup_password_set, R.string.backup_password_warning,
                android.R.string.ok, true, false, onPassword);
    }

    /** The password of a locked backup. [wrong]: the last one typed didn't fit. */
    static void askToRestore(Context context, boolean wrong, Consumer<String> onPassword) {
        show(context, R.string.backup_restore_title, R.string.backup_locked,
                R.string.backup_restore_button, false, wrong, onPassword);
    }

    private static void show(Context context, int title, int message, int button, boolean isNew,
            boolean wrong, Consumer<String> onPassword) {
        final View content = LayoutInflater.from(context)
                .inflate(R.layout.backup_password_dialog, null, false);
        ((TextView) content.findViewById(R.id.backup_password_message)).setText(message);
        final EditText password = content.findViewById(R.id.backup_password);
        final EditText again = content.findViewById(R.id.backup_password_again);
        again.setVisibility(isNew ? View.VISIBLE : View.GONE);
        ((CheckBox) content.findViewById(R.id.backup_password_show))
                .setOnCheckedChangeListener((box, shown) -> {
                    for (EditText field : new EditText[] { password, again }) {
                        final int cursor = field.getSelectionEnd();
                        field.setTransformationMethod(
                                shown ? null : PasswordTransformationMethod.getInstance());
                        field.setSelection(Math.max(cursor, 0));
                    }
                });
        final AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(content)
                .setPositiveButton(button, null)
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        if (wrong) password.setError(context.getString(R.string.backup_password_wrong));
        password.requestFocus();
        // Set here and not above, so the dialog stays open while something is wrong.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final String typed = password.getText().toString();
            if (isNew && typed.length() < BackupPassword.MIN_LENGTH) {
                password.setError(context.getString(R.string.backup_password_short,
                        BackupPassword.MIN_LENGTH));
                password.requestFocus();
            } else if (isNew && !typed.equals(again.getText().toString())) {
                again.setError(context.getString(R.string.backup_password_different));
                again.requestFocus();
            } else if (!typed.isEmpty()) {
                dialog.dismiss();
                onPassword.accept(typed);
            }
        });
    }
}
