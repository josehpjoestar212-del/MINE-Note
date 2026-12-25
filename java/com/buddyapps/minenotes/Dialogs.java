package com.buddyapps.minenotes;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.List;

/**
 * Simple Android framework dialog helpers (confirm, promptText, listPicker).
 */
public final class Dialogs {

    public interface TextCallback {
        void onText(String text);
    }

    public interface IndexCallback {
        void onPick(int index);
    }

    public interface ItemCallback {
        void onPick(int index, String item);
    }

    private Dialogs() {}

    public static AlertDialog confirm(
            Context context, CharSequence title, CharSequence message, Runnable onYes) {
        return confirm(context, title, message, context.getString(R.string.common_ok), context.getString(R.string.common_cancel), onYes, null);
    }

    public static AlertDialog confirm(
            Context context,
            CharSequence title,
            CharSequence message,
            CharSequence yesLabel,
            CharSequence noLabel,
            Runnable onYes) {
        return confirm(context, title, message, yesLabel, noLabel, onYes, null);
    }

    public static AlertDialog confirm(
            Context context,
            CharSequence title,
            CharSequence message,
            CharSequence yesLabel,
            CharSequence noLabel,
            final Runnable onYes,
            final Runnable onNo) {
        AlertDialog.Builder b = Ui.dialogBuilder(context);
        if (title != null) {
            b.setTitle(title);
        }
        if (message != null) {
            b.setMessage(message);
        }
        b.setPositiveButton(yesLabel != null ? yesLabel : "Evet", new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (onYes != null) {
                    onYes.run();
                }
            }
        });
        b.setNegativeButton(noLabel != null ? noLabel : context.getString(R.string.common_cancel), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (onNo != null) {
                    onNo.run();
                }
            }
        });
        AlertDialog dialog = b.create();
        dialog.show();
        return dialog;
    }

    public static AlertDialog promptText(
            Context context, CharSequence title, String defaultText, TextCallback callback) {
        return promptText(context, title, null, defaultText, false, callback);
    }

    public static AlertDialog promptText(
            Context context,
            CharSequence title,
            CharSequence hint,
            String defaultText,
            boolean multiline,
            final TextCallback callback) {
        final EditText input = multiline
                ? Ui.multilineEditText(context, hint, 3)
                : Ui.editText(context, hint);
        if (!multiline) {
            input.setSingleLine(true);
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        if (defaultText != null) {
            input.setText(defaultText);
            input.setSelection(defaultText.length());
        }

        FrameLayout wrapper = new FrameLayout(context);
        int hPad = Ui.dp(context, 20);
        int vPad = Ui.dp(context, 8);
        wrapper.setPadding(hPad, vPad, hPad, vPad);
        wrapper.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog.Builder b = Ui.dialogBuilder(context);
        if (title != null) {
            b.setTitle(title);
        }
        b.setView(wrapper);
        b.setPositiveButton(context.getString(R.string.common_ok), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (callback != null) {
                    callback.onText(input.getText() != null ? input.getText().toString() : "");
                }
            }
        });
        b.setNegativeButton(context.getString(R.string.common_cancel), null);
        AlertDialog dialog = b.create();
        dialog.show();
        input.requestFocus();
        return dialog;
    }

    public static AlertDialog listPicker(
            Context context, CharSequence title, String[] items, final IndexCallback onPick) {
        final String[] safe = items != null ? items : new String[0];
        AlertDialog.Builder b = Ui.dialogBuilder(context);
        if (title != null) {
            b.setTitle(title);
        }
        b.setItems(safe, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (onPick != null) {
                    onPick.onPick(which);
                }
            }
        });
        b.setNegativeButton(context.getString(R.string.common_cancel), null);
        AlertDialog dialog = b.create();
        dialog.show();
        return dialog;
    }

    public static AlertDialog listPicker(
            Context context, CharSequence title, String[] items, final ItemCallback onPick) {
        final String[] safe = items != null ? items : new String[0];
        AlertDialog.Builder b = Ui.dialogBuilder(context);
        if (title != null) {
            b.setTitle(title);
        }
        b.setItems(safe, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (onPick != null && which >= 0 && which < safe.length) {
                    onPick.onPick(which, safe[which]);
                }
            }
        });
        b.setNegativeButton(context.getString(R.string.common_cancel), null);
        AlertDialog dialog = b.create();
        dialog.show();
        return dialog;
    }

    public static AlertDialog listPicker(
            Context context, CharSequence title, List<String> items, IndexCallback onPick) {
        String[] arr = items != null ? items.toArray(new String[0]) : new String[0];
        return listPicker(context, title, arr, onPick);
    }

    public static AlertDialog listPicker(
            Context context, CharSequence title, List<String> items, ItemCallback onPick) {
        String[] arr = items != null ? items.toArray(new String[0]) : new String[0];
        return listPicker(context, title, arr, onPick);
    }

    public static AlertDialog info(Context context, CharSequence title, CharSequence message) {
        AlertDialog.Builder b = Ui.dialogBuilder(context);
        if (title != null) {
            b.setTitle(title);
        }
        if (message != null) {
            b.setMessage(message);
        }
        b.setPositiveButton(context.getString(R.string.common_ok), null);
        AlertDialog dialog = b.create();
        dialog.show();
        return dialog;
    }
}
