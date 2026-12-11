package ru.nanospora.evashadow2;

import java.util.List;
import java.util.function.Predicate;

final class ModelOnboarding {
    static final LocalSpeech.Model RECOMMENDED=LocalSpeech.Model.GIGA4;
    static final List<LocalSpeech.Model> CATALOG=List.of(RECOMMENDED,LocalSpeech.Model.GIGA_PUNCT,LocalSpeech.Model.GIGA,LocalSpeech.Model.WHISPER);
    private ModelOnboarding(){}

    static LocalSpeech.Model read(String raw){
        if(raw==null)return null;
        try{return LocalSpeech.Model.valueOf(raw);}catch(IllegalArgumentException unknown){return null;}
    }

    /** Legacy builds used the dictation key even before adding an explicit selected-model key. */
    static LocalSpeech.Model active(String stored,String legacy,boolean bundled,Predicate<LocalSpeech.Model> ready){
        LocalSpeech.Model explicit=read(stored);
        if(explicit!=null&&ready.test(explicit))return explicit;
        LocalSpeech.Model previous=read(legacy);
        if(explicit==null&&previous!=null&&ready.test(previous))return previous;
        return bundled&&ready.test(RECOMMENDED)?RECOMMENDED:null;
    }

    static LocalSpeech.Model afterInstall(LocalSpeech.Model active,LocalSpeech.Model requested,boolean verified){
        return active!=null?active:verified?requested:null;
    }

    static LocalSpeech.Model initialChoice(LocalSpeech.Model savedChoice,Predicate<LocalSpeech.Model> ready){
        if(savedChoice!=null)return savedChoice;
        if(ready.test(RECOMMENDED))return RECOMMENDED;
        for(var model:CATALOG)if(ready.test(model))return model;
        return RECOMMENDED;
    }

    static String title(LocalSpeech.Model model){
        return switch(model){
            case GIGA4->"GigaAM v4";
            case GIGA_PUNCT->"GigaAM v3 E2E";
            case GIGA->"GigaAM v3";
            case WHISPER->"Whisper Tiny";
        };
    }

    static String descriptor(LocalSpeech.Model model){
        return switch(model){
            case GIGA4->"Русский и английский · с пунктуацией";
            case GIGA_PUNCT->"Русский · с пунктуацией";
            case GIGA->"Русский · без автопунктуации";
            case WHISPER->"Русский · компактная альтернатива";
        };
    }

    static String size(long bytes){return Math.round(bytes/1000000.0)+" МБ";}
    static String detail(LocalSpeech.Model model,boolean ready,boolean bundled){
        String weight=bundled?"В комплекте, без скачивания":ready?"Установлена · "+size(model.installedSize())
            :size(model.archiveSize())+" для скачивания";
        return descriptor(model)+" · "+weight;
    }
}
