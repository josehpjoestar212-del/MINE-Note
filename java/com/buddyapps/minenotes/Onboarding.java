package com.buddyapps.minenotes;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** Creates the one-time, localized mini guide. The preference is set only after a successful save. */
public final class Onboarding {
    private Onboarding() {}

    public static void createIfNeeded(Context context, Store store) {
        if (store == null || I18n.isOnboardingCreated(context)) return;
        final String onboardingNoteId = "onboarding_guide";
        if (store.loadNote(onboardingNoteId) != null) {
            I18n.markOnboardingCreated(context);
            return;
        }
        List<Models.Notebook> notebooks = store.listNotebooks();
        Models.Notebook notebook;
        if (notebooks.isEmpty()) {
            notebook = store.addNotebook(context.getString(R.string.personal_notebook));
        } else {
            notebook = notebooks.get(0);
        }
        Models.NoteDoc doc = new Models.NoteDoc();
        doc.meta.id = onboardingNoteId;
        doc.meta.notebookId = notebook.id;
        doc.meta.title = context.getString(R.string.onboarding_title);
        doc.blocks.clear();
        addSection(doc, context, R.string.onboarding_welcome_heading, R.string.onboarding_welcome_body);
        doc.blocks.add(new Models.Block(BlockRegistry.DIVIDER));
        addSection(doc, context, R.string.onboarding_blocks_heading, R.string.onboarding_blocks_body);
        addSection(doc, context, R.string.onboarding_first_heading, R.string.onboarding_first_body);
        addSection(doc, context, R.string.onboarding_editor_heading, R.string.onboarding_editor_body);
        addSection(doc, context, R.string.onboarding_types_heading, R.string.onboarding_types_body);
        addTodo(doc, context);
        addSection(doc, context, R.string.onboarding_text_heading, R.string.onboarding_text_body);
        addSection(doc, context, R.string.onboarding_lists_heading, R.string.onboarding_lists_body);
        addSection(doc, context, R.string.onboarding_media_heading, R.string.onboarding_media_body);
        addSection(doc, context, R.string.onboarding_manage_heading, R.string.onboarding_manage_body);
        addSection(doc, context, R.string.onboarding_export_heading, R.string.onboarding_export_body);
        addSection(doc, context, R.string.onboarding_settings_heading, R.string.onboarding_settings_body);
        addSection(doc, context, R.string.onboarding_storage_heading, R.string.onboarding_storage_body);
        addSection(doc, context, R.string.onboarding_tips_heading, R.string.onboarding_tips_body);
        if (store.saveNote(doc)) I18n.markOnboardingCreated(context);
    }

    private static void addSection(Models.NoteDoc doc, Context context, int heading, int body) {
        doc.blocks.add(Models.Block.heading(context.getString(heading), 2));
        doc.blocks.add(Models.Block.paragraph(context.getString(body)));
    }

    private static void addTodo(Models.NoteDoc doc, Context context) {
        Models.Block block = BlockRegistry.create(BlockRegistry.TODO);
        try {
            JSONArray items = new JSONArray()
                    .put(new JSONObject().put("text", context.getString(R.string.default_todo_1)).put("checked", false))
                    .put(new JSONObject().put("text", context.getString(R.string.default_todo_2)).put("checked", false));
            block.data.put("items", items);
        } catch (Exception ignored) {}
        doc.blocks.add(block);
    }
}
