package ru.nanospora.evashadow2;

import java.util.Objects;
import java.util.Set;

final class ModelOnboardingChecks {
    static void run(){
        var v4=LocalSpeech.Model.GIGA4;
        var v3=LocalSpeech.Model.GIGA;
        var punct=LocalSpeech.Model.GIGA_PUNCT;
        var whisper=LocalSpeech.Model.WHISPER;
        eq(v4,ModelOnboarding.CATALOG.get(0));
        eq(4,Set.copyOf(ModelOnboarding.CATALOG).size());
        eq("160 МБ",ModelOnboarding.size(v4.archiveSize()));
        eq("170 МБ",ModelOnboarding.size(punct.archiveSize()));
        eq("163 МБ",ModelOnboarding.size(v3.archiveSize()));
        eq("116 МБ",ModelOnboarding.size(whisper.archiveSize()));
        eq(v4,ModelOnboarding.initialChoice(null,model->false));
        eq(whisper,ModelOnboarding.initialChoice(null,model->model==whisper));
        eq(punct,ModelOnboarding.initialChoice(punct,model->model==v4));
        eq(null,ModelOnboarding.active(null,null,false,model->model==v4));
        eq(v3,ModelOnboarding.active("GIGA",null,true,model->model==v3||model==v4));
        eq(v3,ModelOnboarding.active(null,"GIGA",false,model->model==v3));
        eq(null,ModelOnboarding.active("GIGA",null,false,model->model==v4));
        eq(v4,ModelOnboarding.active(null,null,true,model->model==v4));
        eq(v4,ModelOnboarding.afterInstall(null,v4,true));
        eq(punct,ModelOnboarding.afterInstall(null,punct,true));
        eq(v3,ModelOnboarding.afterInstall(v3,v4,true));
        eq(null,ModelOnboarding.active("GIGA","GIGA",false,model->false)); // legacy default without files
        eq(v4,ModelOnboarding.afterInstall(ModelOnboarding.active("GIGA","GIGA",false,model->model==v4),v4,true));
        // A different model may have been explicitly activated while the archive was downloading.
        eq(null,ModelOnboarding.active(null,null,false,model->false));
        var activeAtCompletion=ModelOnboarding.active("WHISPER","WHISPER",false,model->model==whisper||model==v4);
        eq(whisper,ModelOnboarding.afterInstall(activeAtCompletion,v4,true));
        eq(null,ModelOnboarding.afterInstall(null,v4,false));
        eq(v3,ModelOnboarding.afterInstall(v3,v4,false));
        if(!ModelOnboarding.detail(v4,false,false).contains("Русский и английский")
                ||!ModelOnboarding.detail(v4,true,true).contains("без скачивания"))
            throw new AssertionError("Model disclosure missing");
    }
    private static void eq(Object expected,Object actual){
        if(!Objects.equals(expected,actual))throw new AssertionError("Model onboarding: expected="+expected+", got="+actual);
    }
}
