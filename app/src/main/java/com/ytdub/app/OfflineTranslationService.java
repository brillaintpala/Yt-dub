package com.ytdub.app;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import java.util.Set;

/** ML Kit translation runs on device. Only downloadModels requests model downloads. */
final class OfflineTranslationService implements AutoCloseable {
    private final Translator translator;
    OfflineTranslationService(String source, String target) {
        String from=TranslateLanguage.fromLanguageTag(source), to=TranslateLanguage.fromLanguageTag(target);
        if(from==null || to==null) throw new IllegalArgumentException("Language is not supported by on-device translation.");
        if(from.equals(to)) throw new IllegalArgumentException("Choose different source and target languages.");
        translator=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());
    }
    Task<Void> downloadModels() {return translator.downloadModelIfNeeded(new DownloadConditions.Builder().requireWifi().build());}
    Task<String> translate(String text) {return translator.translate(text);}
    static Task<Set<TranslateRemoteModel>> installed() {return RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class);}
    static Task<Void> remove(TranslateRemoteModel model) {return RemoteModelManager.getInstance().deleteDownloadedModel(model);}
    @Override public void close() {translator.close();}
}
